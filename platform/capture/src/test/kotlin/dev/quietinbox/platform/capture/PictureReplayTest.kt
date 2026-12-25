package dev.quietinbox.platform.capture

import dev.quietinbox.core.identity.IdentityResolver
import dev.quietinbox.core.model.NotificationShape
import dev.quietinbox.core.model.NotificationTemplate
import dev.quietinbox.core.parser.ParserRegistry
import dev.quietinbox.core.reconcile.Decision
import dev.quietinbox.core.reconcile.KnownKind
import dev.quietinbox.core.reconcile.MessageWindow
import dev.quietinbox.core.reconcile.Reconciler
import dev.quietinbox.core.testing.Fixtures
import dev.quietinbox.parsers.apps.AppParsers
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/** A new active post can change style without changing the chat or the Android key. */
class PictureReplayTest : FunSpec({
    val parser = ParserRegistry(AppParsers.all())
    val resolver = IdentityResolver()
    val reconciler = Reconciler()
    val picture = Fixtures.base("Alice", null).copy(template = NotificationTemplate.BIG_PICTURE, hasPicture = true)

    class Stream {
        val windows = mutableMapOf<String, MessageWindow>()

        fun post(shape: NotificationShape, time: Long): List<Decision> {
            val snapshot = Fixtures.snapshot(shape, postedAt = time)
            val batch = parser.parse(snapshot)
            val id = resolver.resolve(snapshot, batch)
            id.identityKey shouldBe "title:Alice"
            val result = reconciler.reconcile(snapshot.notificationKey, batch.messages, windows[id.streamKey], { null }, time)
            windows[id.streamKey] = result.newWindow
            return result.decisions
        }
    }

    test("a captionless picture between A and A B does not make a second copy of A") {
        val stream = Stream()
        stream.post(Fixtures.messaging("Alice") { message("Alice", "A", 100) }, 100).single().shouldBeInstanceOf<Decision.New>()
        stream.post(picture, 200).single().shouldBeInstanceOf<Decision.New>()
        stream.post(picture, 200).single().shouldBeInstanceOf<Decision.Known>()
        val next = stream.post(Fixtures.messaging("Alice") {
            message("Alice", "A", 100)
            message("Alice", "B", 300)
        }, 300)
        next.first().shouldBeInstanceOf<Decision.Known>().kind shouldBe KnownKind.REPOST
        next.last().shouldBeInstanceOf<Decision.New>().candidate.body shouldBe "B"
    }

    test("two bitmap posts a minute apart can both be copied even when the app reuses its notification time") {
        val stream = Stream()
        val bitmap = picture.copy(whenEpochMs = 100)
        stream.post(bitmap, 100).single().shouldBeInstanceOf<Decision.New>()
        stream.post(bitmap, 60_100).single().shouldBeInstanceOf<Decision.New>()
        stream.post(bitmap, 60_100).single().shouldBeInstanceOf<Decision.Known>().kind shouldBe KnownKind.REPOST
        val uri = picture.copy(pictureUri = "content://photo/1")
        stream.post(uri, 70_100).single().shouldBeInstanceOf<Decision.New>()
        stream.post(uri, 80_100).single().shouldBeInstanceOf<Decision.Known>()
        stream.post(uri.copy(pictureUri = "content://photo/2"), 90_100).single().shouldBeInstanceOf<Decision.New>()
    }
})
