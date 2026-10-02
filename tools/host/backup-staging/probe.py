#!/usr/bin/env python3
"""Compile and exercise the actual BackupStager.kt with explicit dependency doubles.

HOST scope only. Json is an exact-line-to-record lookup, NOT kotlinx.serialization.
Android/SQLCipher/AEAD/Gradle are not executed. The production reader, staging lists,
limits, header/count checks and exception propagation are executed unmodified.
"""
from __future__ import annotations
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

STUBS = {
    "Database.kt": '''package dev.quietinbox.platform.storage.db
object QuietInboxDatabase { const val VERSION = 4 }
''',
    "Records.kt": '''package dev.quietinbox.platform.backup
sealed interface BackupRecord {
 data class Manifest(val formatVersion: Int, val schemaVersion: Int, val expected: Counts): BackupRecord
 data class Source(val name: String): BackupRecord
 data class Conversation(val id: Long): BackupRecord
 data class Message(val body: String): BackupRecord
 data class Revision(val body: String): BackupRecord
 data class Media(val dataBase64: String, val mimeType: String?): BackupRecord
 data class End(val actual: Counts): BackupRecord
 companion object { fun serializer() = Unit }
}
data class Counts(val sources:Int=0,val conversations:Int=0,val messages:Int=0,val revisions:Int=0,val media:Int=0)
object BackupCrypto { const val FORMAT_VERSION: Byte = 1 }
object BackupLimits {
 const val MAX_LINE_CHARS=16*1024*1024
 const val MAX_RECORDS=2_000_000
 const val MAX_STAGED_MEDIA_BYTES=256L*1024*1024
 const val MAX_STAGED_TEXT_CHARS=16L*1024*1024
}
sealed class BackupResult {
 class Failed: BackupResult()
 enum class Reason { BAD_HEADER,UNSUPPORTED_VERSION,TOO_LARGE,COUNT_MISMATCH,TRUNCATED }
}
''',
    "Json.kt": '''package kotlinx.serialization.json
import dev.quietinbox.platform.backup.BackupRecord
class Json(private val records: Map<String, BackupRecord>) {
 fun decodeFromString(serializer: Unit, line: String): BackupRecord =
  records[line] ?: throw IllegalArgumentException("unregistered synthetic record; host decoder double")
}
''',
}
PROBE = r'''package dev.quietinbox.platform.backup
import java.io.BufferedReader
import java.io.StringReader
import java.io.IOException
import kotlinx.serialization.json.Json

private data class Encoded(val wire: String, val value: BackupRecord)
private fun manifest(c: Counts=Counts(), format:Int=1, schema:Int=4) = Encoded(
 """{"type":"manifest","formatVersion":$format,"schemaVersion":$schema,"s":${c.sources},"m":${c.media}}""",
 BackupRecord.Manifest(format,schema,c))
private fun end(c: Counts=Counts()) = Encoded("""{"type":"end","s":${c.sources},"m":${c.media}}""",BackupRecord.End(c))
private fun source() = Encoded("""{"type":"source","name":"synthetic source"}""", BackupRecord.Source("synthetic source"))
private fun media(n:Int, payload:String="", mime:String="image/png") = Encoded(
 """{"type":"media","id":$n,"dataBase64":"$payload","mimeType":"$mime"}""", BackupRecord.Media(payload,mime))
private class Stream(val lines:List<Encoded>) {
 val json = Json(lines.associate { it.wire to it.value })
 val textBudget = lines.sumOf { (it.wire.length - ((it.value as? BackupRecord.Media)?.dataBase64?.length ?: 0)).toLong() }
 val raw = lines.joinToString("\n", postfix="\n") { it.wire }
 fun reader() = raw.reader().buffered()
 fun stage(text:Long=1_000_000, bytes:Long=1_000_000, chars:Int=4096, records:Int=100) =
  BackupStager(json,maxStagedTextChars=text,maxStagedMediaBytes=bytes,maxLineChars=chars,maxRecords=records).stage(reader())
}
private fun eq(expected:Any?,actual:Any?) { check(expected==actual) { "expected=$expected actual=$actual" } }
private fun reject(reason:BackupResult.Reason, message:String?=null, block:()->Unit) {
 val ex = try { block(); null } catch(e:StagingException) { e }
 check(ex != null) { "expected rejection $reason but stage returned successfully" }
 eq(reason,ex.reason)
 if(message!=null) eq(message,ex.message)
}
private class ReadBudgetExceeded: IOException("host read watchdog fired")
fun main() {
 var total=0; var failures=0
 fun test(name:String, block:()->Unit) {
  total++
  try { block(); println("PASS\t$name") }
  catch(e:Throwable) { failures++; println("FAIL\t$name\t${e.javaClass.simpleName}: ${e.message}") }
 }
 val empty=Stream(listOf(manifest(),end()))
 val counts=Counts(sources=1)
 val normal=Stream(listOf(manifest(counts),source(),end(counts)))
 test("valid LF stream stages source unchanged") { eq("synthetic source",normal.stage().sources.single().name) }
 test("CRLF separators preserve all records") {
  val raw=normal.lines.joinToString("\r\n",postfix="\r\n") { it.wire }
  eq(1,BackupStager(normal.json).stage(raw.reader().buffered()).sources.size)
 }
 test("mixed LF and CRLF separators preserve records") {
  val raw=normal.lines.mapIndexed { i,r -> r.wire + if(i%2==0) "\r\n" else "\n" }.joinToString("")
  eq(1,BackupStager(normal.json).stage(raw.reader().buffered()).sources.size)
 }
 test("valid final end without trailing newline") {
  eq(1,BackupStager(normal.json).stage(normal.raw.trimEnd('\n').reader().buffered()).sources.size)
 }
 test("LF accepts exact character bound") { eq(1,normal.stage(chars=normal.lines.maxOf { it.wire.length }).sources.size) }
 test("CRLF accepts exact character bound") {
  val raw=normal.lines.joinToString("\r\n",postfix="\r\n") { it.wire }
  eq(1,BackupStager(normal.json,maxLineChars=normal.lines.maxOf { it.wire.length }).stage(raw.reader().buffered()).sources.size)
 }
 test("line limit rejects before unbounded reads") {
  var reads=0
  val r=object:BufferedReader(StringReader("")) {
   override fun read():Int { reads++; if(reads>40) throw ReadBudgetExceeded(); return 'x'.code }
  }
  reject(BackupResult.Reason.TOO_LARGE,"line") { BackupStager(empty.json,maxLineChars=8).stage(r) }
  eq(9,reads)
 }
 test("non-media exact aggregate text bound") { eq(1,normal.stage(text=normal.textBudget).sources.size) }
 test("non-media one above aggregate text bound") { reject(BackupResult.Reason.TOO_LARGE,"text") { normal.stage(text=normal.textBudget-1) } }
 test("base64 payload excluded but metadata counted at exact bound") {
  val s=Stream(listOf(manifest(Counts(media=1)),media(1,"A".repeat(1024)),end(Counts(media=1))))
  eq(1,s.stage(text=s.textBudget,bytes=768).media.size)
 }
 test("one metadata character beyond text budget is rejected") {
  val s=Stream(listOf(manifest(Counts(media=1)),media(1,"A".repeat(256)),end(Counts(media=1))))
  reject(BackupResult.Reason.TOO_LARGE,"text") { s.stage(text=s.textBudget-1) }
 }
 test("empty base64 cannot exempt large media metadata") {
  val s=Stream(listOf(manifest(Counts(media=1)),media(1,"", "m".repeat(512)),end(Counts(media=1))))
  reject(BackupResult.Reason.TOO_LARGE,"text") { s.stage(text=s.lines.first().wire.length+s.lines.last().wire.length+128L,bytes=0) }
 }
 test("several small media metadata records share one budget") {
  val s=Stream(listOf(manifest(Counts(media=4))) + (1..4).map { media(it) } + end(Counts(media=4)))
  reject(BackupResult.Reason.TOO_LARGE,"text") { s.stage(text=s.textBudget-1,bytes=0) }
 }
 test("empty media payload accepts exact metadata budget") {
  val s=Stream(listOf(manifest(Counts(media=1)),media(1),end(Counts(media=1))))
  eq(1,s.stage(text=s.textBudget,bytes=0).media.size)
 }
 test("media byte bound still rejects oversized payload") {
  val s=Stream(listOf(manifest(Counts(media=1)),media(1,"A".repeat(16)),end(Counts(media=1))))
  reject(BackupResult.Reason.TOO_LARGE,"media") { s.stage(bytes=11) }
 }
 test("media byte bound accepts equality") {
  val s=Stream(listOf(manifest(Counts(media=1)),media(1,"A".repeat(16)),end(Counts(media=1))))
  eq(1,s.stage(bytes=12).media.size)
 }
 test("raw CR embedded in a record is rejected not removed") {
  val raw=normal.raw.replace("synthetic source","synthetic\r source")
  reject(BackupResult.Reason.BAD_HEADER,"record line ending") { BackupStager(normal.json).stage(raw.reader().buffered()) }
 }
 test("bare CR separator is rejected not concatenated") {
  reject(BackupResult.Reason.BAD_HEADER,"record line ending") { BackupStager(empty.json).stage(empty.lines.joinToString("\r") { it.wire }.reader().buffered()) }
 }
 test("standalone CR after end is not silently accepted as EOF") {
  reject(BackupResult.Reason.BAD_HEADER,"record line ending") { BackupStager(empty.json).stage((empty.raw+"\r").reader().buffered()) }
 }
 test("CR-only input is rejected within two reads") {
  var reads=0
  val reader=object:BufferedReader(StringReader("")) {
   override fun read():Int { reads++; if(reads>32) throw ReadBudgetExceeded(); return '\r'.code }
  }
  reject(BackupResult.Reason.BAD_HEADER,"record line ending") { BackupStager(empty.json,maxLineChars=8).stage(reader) }
  eq(2,reads)
 }
 test("reader IOException propagates with same identity") {
  val sentinel=IOException("synthetic read failure")
  val r=object:BufferedReader(StringReader("")) { override fun read():Int=throw sentinel }
  try { BackupStager(empty.json).stage(r); error("expected IOException") } catch(e:IOException) { check(e===sentinel) }
 }
 test("empty input remains truncated") { reject(BackupResult.Reason.TRUNCATED,"no manifest") { BackupStager(empty.json).stage("".reader().buffered()) } }
 test("missing end remains truncated") { reject(BackupResult.Reason.TRUNCATED,"no end record") { Stream(listOf(manifest())).stage() } }
 test("record after end remains rejected") { reject(BackupResult.Reason.COUNT_MISMATCH,"data after end") { Stream(listOf(manifest(),end(),source())).stage() } }
 test("record count limit remains enforced") { reject(BackupResult.Reason.TOO_LARGE,"records") { normal.stage(records=2) } }
 test("first record must still be manifest") { reject(BackupResult.Reason.BAD_HEADER,"manifest must come first") { Stream(listOf(source(),end())).stage() } }
 test("duplicate manifest remains rejected") { reject(BackupResult.Reason.BAD_HEADER,"duplicate manifest") { Stream(listOf(manifest(),manifest(),end())).stage() } }
 test("unknown format rejected") { reject(BackupResult.Reason.UNSUPPORTED_VERSION) { Stream(listOf(manifest(format=2),end())).stage() } }
 test("older schema still accepted") { eq(1,Stream(listOf(manifest(schema=1),end())).stage().manifest.schemaVersion) }
 test("end counts still checked") { reject(BackupResult.Reason.COUNT_MISMATCH,"end counts") { Stream(listOf(manifest(counts),source(),end())).stage() } }
 test("manifest counts still checked") { reject(BackupResult.Reason.COUNT_MISMATCH,"manifest counts") { Stream(listOf(manifest(),source(),end(counts))).stage() } }
 println("RESULT total=$total failed=$failures")
 if(failures!=0) throw IllegalStateException("$failures/$total host staging contracts failed")
}
'''

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    source = args.source or root/'platform/backup/src/main/kotlin/dev/quietinbox/platform/backup/BackupStager.kt'
    compiler, java = shutil.which('kotlinc'), shutil.which('java')
    if not compiler or not java or not source.is_file():
        print('BLOCKED_ENV: kotlinc/java or source missing', file=sys.stderr)
        return 2
    raw = source.read_bytes()
    print('source_sha256='+hashlib.sha256(raw).hexdigest(), flush=True)
    print('source_git_blob='+hashlib.sha1(b'blob '+str(len(raw)).encode()+b'\0'+raw).hexdigest(), flush=True)
    with tempfile.TemporaryDirectory(prefix='quietinbox-backup-staging-') as tmp:
        work=Path(tmp)
        for name, text in STUBS.items():
            (work/name).write_text(text,encoding='utf-8')
        (work/'Probe.kt').write_text(PROBE,encoding='utf-8')
        jar=work/'probe.jar'
        try:
            p=subprocess.run([compiler,str(source),*[str(work/n) for n in STUBS],str(work/'Probe.kt'),'-include-runtime','-d',str(jar)],capture_output=True,text=True,timeout=90)
            if p.returncode:
                print(p.stdout,end=''); print(p.stderr,end='',file=sys.stderr)
                return p.returncode
            return subprocess.run([java,'-jar',str(jar)],timeout=20).returncode
        except subprocess.TimeoutExpired as e:
            print('FAIL: process deadline exceeded: '+str(e),file=sys.stderr)
            return 1

if __name__=='__main__':
    raise SystemExit(main())
