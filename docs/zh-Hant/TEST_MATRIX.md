> English: [../TEST_MATRIX.md](../TEST_MATRIX.md)

# 測試層級與目前的涵蓋範圍

層級依循計畫 §15。工具與產品分開看待：fixture DSL 與合成發布器是測試工具，絕不是關於真實來源 App 的
證據。

| 層級 | 判準（Oracle） | 現有內容 | 執行方式 |
| --- | --- | --- | --- |
| L0 契約與 fixture | 手寫的預期值 | `core:testing` Fixtures DSL；每個解析器測試都是一個帶有明確預期批次的合成 fixture | JVM |
| L1 JVM 重播 | 純 Kotlin 的 parser／identity／reconcile／analytics | `core:*` 125 個測試（model 36——`SearchNormalizerTest` 12、`DeviceMakerTest` 2 與 `SourceEvidenceTest` 22，分級規則見下一列——parser 24、identity 5、reconcile 26（含 `ReconcilerIdAlignmentTest`）、analytics 34）、`parsers:apps` 53 個（群組內文剛好在換行處被截斷時，批次會說有一整列遺失；截在最後一列內部時只有該列自己的標籤、批次不多說；沒被截的群組內文與 adapter 不拆列的內文都絕不宣稱遺失列）、`app` 13 個（提醒 5，含 `ReminderPolicy`；App 鎖 8）；兩個 1,000 次迭代的性質測試（property test）：不同的內容必須恰好被接受一次（seed 20260905）、沒有 id 的重複內容絕不可重複，且重播絕不可縮小視窗（seed 20260906） | `./gradlew :core:model:test :core:parser:test :core:identity:test :core:reconcile:test :core:analytics:test :parsers:apps:test` |
| 來源驗證分級 | 有 adapter 不是真機結果；分級不跨不同 cohort 繼承 | `SourceEvidenceTest`（22 個：五個已知 adapter 預設 `SYNTHETIC_ONLY`；空目錄、或只有 hasAdapter 而沒有證據，是 `UNTESTED`；未知套件是 `UNTESTED`；`REAL_DEVICE_PASSED` 必須 adapter id 與版本、來源版本、API、OEM、裝置與語言全部吻合，任一欄空白或不同都不繼承；合成證據只認相同的 adapter id 與版本，parser 版本不同不繼承，`adapterVersion` 空白是 `UNTESTED`；相同的合成 parser 與版本在不同裝置上仍是 `SYNTHETIC_ONLY`） | `./gradlew :core:model:test` |
| L2 Android 發布器 | 透過自家 package 產生的真實通知回呼 | `SyntheticNotifications`（MessagingStyle、BigText）；引導流程步驟 4 | 裝置、手動 |
| L3 真實來源 App | 兩個知情同意的測試帳號、錄影紀錄 | **未執行** | — |
| L4 故障與效能 | 終止 process、Doze、首次解鎖、撤銷、磁碟上限 | 整組**未執行**（程式中已有 commit 圍籬（generation）；尚無注入故障的測試）。2026-12-24 以 release 版在 API 30 模擬器手動量過一次：從 0.1.5 帶過來 20,000 則訊息，一次性的搜尋索引更新在背景花 21 秒，首個畫面 0.2–0.5 秒出現，期間每秒一則通知都有存下 | — |
| L5 發行產物 | 合併後的 manifest、權限傾印、可重現建置 | `tools/check-permissions.sh`（CI）；尚無 SBOM／重建比對 | CI |
| 設計系統 | 頭像單字；明確指定語系的時間格式；圖表 | `MonogramTest`（8 個：漢字、假名、諺文名字取一個字，泰文名字取第一個子音，拉丁與由右至左書寫的名字取兩個縮寫，空白給 `?`，emoji 絕不被切成一半，印地文名字不會留下多餘的連接符）、`TimeFormatTest`（3 個：日文與韓文的日期時間以指定語系呈現，絕不用程序預設；跨日的時段會寫出結束在哪一天）、真機測試 `ChartsTest`（3 個：長條下方的小時就是那條長條的小時，由左至右與由右至左都是；放大字體時標籤也不會被截斷） | `./gradlew :core:designsystem:testDebugUnitTest :core:designsystem:connectedDebugAndroidTest` |
| 字串目錄 | 15 種語言都帶有預設目錄的所有名稱與佔位符，複數形剛好是該語言需要的；標籤放得下；字串目錄、`AppLanguage.CHOICES`、`locales_config.xml` 與 `localeFilters` 的語言一致；商店文字在 Google Play 字數內，且有目前版本的更新說明；不得再寫已失效的擁有者 GitHub 帳號；`about_source` 必須寫 `gitlab.com/aa22396584/quietinbox` | `tools/check-strings.py`（`core:designsystem`、`platform:capture`、`platform:backup`、`fastlane/metadata/android`）；Android lint 的 `MissingTranslation` 也是錯誤 | `python3 tools/check-strings.py`（CI） |
| 隱藏或計數訊息的字句 | 每種語言：保留並標示，或讀成數量；一般文字仍是訊息 | `LocalizedPhrasesTest`（9 個）、`WhatsAppParserTest`、`InstagramParserTest`；除 Android 自己的句子外都是合成資料 | `./gradlew :core:parser:test :parsers:apps:test` |
| 可閱讀的匯出 | 跳脫字元、公式防護、不含過期副本、寫出中斷及其來源 App、讀取被拒就是失敗；開始匯出的頁面關掉後檔案仍會寫完 | `ReadableWriterTest`（10 個）、真機測試 `ReadableExportServiceTest`（5 個） | `./gradlew :platform:backup:testDebugUnitTest :platform:backup:connectedDebugAndroidTest` |
| 主機工具 | 儀器測試報告 fail-closed；模擬器監督；相容性文件契約 | `tools/tests/test_check_instrumented.py` 的 `TestCheckInstrumentedCLI`（37 個：缺報告、零測試、全跳過、壞 XML、計數不符都失敗；一個模組不能掩蓋另一個）；`tools/tests/test_ci_emulator.py` 的 `TestCiEmulatorLifecycle`（34 個：不接管、也不清掉不屬於自己的裝置；卡住與逾時有界；KVM、ABI、API 與埠的檢查 fail-closed；清理保留 payload 的結束碼；忽略 TERM 的子程序仍會被 reap；payload 參數不會被 shell 插值）；`tools/tests/test_compatibility_docs.py` 的 `CompatibilityDocumentationContractTest`（6 個：雙語 T001／T004／T016／T017／T045 維持未執行的流程、證據表頭與 issue form 都在、升級範圍綁定單一組態、GitHub workflow 檔有文件契約步驟） | `python3 -m unittest discover -s tools/tests -p 'test_*.py'` |
| 真機測試（instrumented）儲存 | 真實的 SQLCipher + Room 遷移 | `VaultRoundTripTest`（日誌 → commit → 搜尋 → 抑制 → 以持久化的金鑰重新開啟；刪除的會話在重播後不會復活；文字完全相同、但這次知道自己被截短的 repost，會把原本宣稱完整的那一列標記起來）、`MigrationTest`（對照匯出的 schema 執行 1→2、2→3 與 3→4；3→4 斷言兩個可為 null 的新欄位在既有列上都回傳 null、待處理的 journal 列保有 payload 與狀態且回傳「尚未記錄損失」——那正是它的事實，因為 0.1.3 從未記錄這種損失——並且之後可以插入帶來源的缺口與已結清的 journal 列）、`DemoDataTest`（示範資料寫入 → 筆數與投影 → 重複寫入不重複 → 清除後不留痕跡；App 語言為 zh-Hans／ja／ko 時，寫入內容經 `DemoLocalisation` 在地化；收件匣 lastActivity 是可見副本的 max observedAt，不是 sortKey）、`DeletionGraphTest`（17 個：journal 離開 PENDING 即清空 payload；刪除最新訊息後重算投影；到期副本在 retention 跑之前就隱藏、跑之後投影重算；移除來源並刪資料後不留任何東西；刪除全部經驗證且沒有快取的 cipher 沿用舊金鑰；空對話清理會留下尚未到期的 AMBIGUOUS_REPEAT、以及 empty-id 掃描後才 commit 的副本，真正全空的舊對話仍會刪除；收件匣與對話標題的預覽與筆數在新鮮查詢、時鐘跨過到期且沒有寫入、以及離開畫面再回來時，都不再顯示已到期副本；empty-id 查詢本身不會回傳仍保有未到期 AMBIGUOUS_REPEAT 的會話；未滿七天的空會話會留下；該筆重複到期後，掃除會先刪它再刪空會話；與掃除同時發生的 commit 不會丟掉新訊息；收件匣時鐘在沒有寫入時隱藏到期副本，時鐘往回調會再顯示；下一次到期查詢走 `index_message_expiresAtEpochMs`，不掃描 `message`）、`PauseLeftBehindTest`（4 個：舊版只放在記憶體裡的暫停，之後沒有任何擷取時，更新後仍然有效；先前重新啟動弄丟的暫停，會在擷取恢復的時刻結束；暫停它的那個程序自己重新連線不算結束；沒有暫停就沒有東西要還原）、`SearchPagingTest`（5 個：舊版建立索引的訊息更新後仍搜得到；被還原打斷的索引更新會在同一個程序裡再試一次；搜尋可以限定一個對話與日期；250 筆假陽性候選既藏不住真命中也不會讓頁面不足額，游標續頁不重疊；刪除 token 會抑制同一 post 的重播、但不抑制之後同文字的新 post）、`MediaExportBoundTest`（1 個：空表的 `maxId` 為 0，帶上限的匯出分頁排除快照之後才寫入的 blob）、`SourcePolicyTransactionTest`（13 個:停用會把旗標與缺口一起寫入;把旗標設成它已經是的值不寫入任何東西;缺口寫入失敗時旗標也不會被提交;移除來源會在同一個 transaction 內關閉它的缺口;「移除並刪除資料」保留區間、只抹去名稱,且不影響其他來源;retention 只清除已結束的缺口,仍在進行中的保留下來;停用來源會把它待處理列帶進來的損失一併結清、再把那些列丟棄,結清失敗時該列維持 PENDING、認領未被消耗、來源也仍是開啟,兩種 remove 分支中途失敗時來源、待處理列與缺口都原封不動,其中 `deleteData = false` 那條在拋錯前先寫下可觀察的東西;而一次已經走到七道圖形刪除中最後一道、才被 trigger 中止的移除,會把每一列都放回去——會話、訊息、媒體列、checkpoint、抑制、摘要與診斷——而且完全不動媒體檔案,因為檔案只從已提交交易回傳的清單裡刪除（協調器自己的測試跑在 mock 的 repository 上、只能證明它把工作交出去,真正的價值在這裡判定）、`JournalLossTransactionTest`（50 個:接受事件時把它帶來的損失一起寫入;同一 eventId 再次投遞不會二次記錄;損失寫不進去時該事件也不被接受;舊版帶進來的損失無論被幾道流程詢問都只由一次認領記錄;缺口寫不進去的認領不會被消耗;本版已接受的事件早已結清、無法再被認領;已離開 PENDING 的列完全無法認領;一再失敗的結清絕不消耗事件的 commit 額度;以及 commit 額度真的用盡時該列落入的那個洞的形狀（issue #28）;結清走訪在六種分頁大小下（含一種剛好等於列數）都恰好走訪該來源每一列一次且順序相同,其中三列共用同一毫秒,讓 eventId 這個決勝欄真的承重,整頁都解不出來時走訪仍會前進;它的查詢計畫是對複合索引的 seek、沒有暫時 B-tree;寫不進去的結清會讓該列進入延後狀態,payload、認領與 commit 額度都完好,離開 replay 的頁面讓後面的列被走到,下一輪 pass 恢復時再回來,而來源被丟棄前的走訪仍然看得到它；認領會回報它找到的是四種情況中的哪一種，其中只有兩種代表缺口已在磁碟上；已結清的列無法被退回延後狀態；整頁都解不出來的頁面是空的、而且仍然指向下一頁；查詢計畫是從 DAO 自己執行的那個 statement 解釋出來的，並且斷言游標是索引範圍的一部分、而不是套在其後的過濾；恢復某一個來源的延後列不會動到另一個來源的；parser 證明的損失會寫在儲存該批次的 commit 內，也寫在什麼都不儲存的那個 commit 出口上，而紀錄寫不進去的 commit 什麼都不儲存、列維持 PENDING；以及 issue #28 在真實金庫上：被放棄的列其紀錄與標記一起寫入且只寫一次；被拒絕的紀錄讓列維持 PENDING、額度與 payload 不動、停放在頁面之外、恢復後回到頁面；已結清的列停放再恢復後仍是已結清、認領仍是已消耗——接受路徑與舊版帶入路徑各測一次；四種候選讀取對四個值的看法一致，同一組資料在非空排除清單下只回傳未排除來源的 0/1；缺口已落地但標記被拒絕時會一起回滾；停放後恢復並成功 commit 的列什麼都沒丟；在認領之前就被停放的列回答「已延後」且不寫缺口；連停放都被金庫拒絕時列留在原地；已離開 PENDING 的列既不計費也不記錄；已接受事件的 PARSE 或 DECODE 失敗——GitLab #30，原追蹤單的 #33——會在同一個交易裡把列標成 FAILED，並寫一筆有界的 PARSE_FAILED 或 PAYLOAD_UNREADABLE 缺口；缺口或 trigger 寫失敗時兩者一起回滾，然後把列停放；來源政策已經丟棄的列不會被覆寫；重複或並行的終結呼叫不會寫第二筆缺口；取消維持 PENDING 而不是延後；一整頁壞列不會餓死後面的列，含真實協調器對 Room 的 200 與 400）——共 100 個 | `./gradlew :platform:storage:connectedDebugAndroidTest` |
| 真機測試 到期批次 | 到期訊息的 id 在刪除交易內選出 | `RetentionExpiredBatchTest`（5 個：到期批次刪掉它的媒體、留下未到期與無期限的副本；到期時間被延長的副本不會被先前的 id 清單刪掉；投影失敗會回滾訊息與媒體列且不動檔案；重疊的掃除不會把同一列算兩次；超過一批（每批 500）時回報的刪除數就是實際刪除數） | `./gradlew :platform:storage:connectedDebugAndroidTest` |
| 真機測試（instrumented）備份 | 真實金庫上的匯出 → 清空 → 匯入；維護閘門 | `BackupRoundTripTest`（6 項：還原不會縮短副本的保留時間；已過期但還沒清掉的副本會用同一筆重新顯示；備份只含看得見的副本、回報讀不到的媒體、還原後投影重算且媒體檔以目前金鑰可解密，且匯出時略過 blob、訊息仍為 LOCAL_COPY 的還原會把 `skippedMedia` 計入，設定頁才能警告；exclusive 進行中的匯出會被拒絕；不論先還原哪一份備份，合併都會補上既有列缺少的截短標籤；第二次完整匯入會把媒體接到既有 FAILED 列、不複製列、不動健康附件、也不覆蓋 DISABLED_BY_USER） | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 真機測試 還原中斷 | 在每個出口被切斷的還原，只留下其資料列指向的檔案 | `BackupCancellationTest`（3 個：提交後的取消回傳已落地的還原、保留已連結的檔、移除未使用的 blob，第二次匯入不重複列；位元組解不出來的 blob 讓其訊息標為 `FAILED` 並計入結果；交易內的取消會回滾資料列並移除每一個檔）。負對照：把修剪移出交易使隨後的 `check` 失敗；拿掉 `catch` 的清理 | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 真機測試 匯入卡住 | 不合作的備份 `read` 不得佔住 exclusive 維護 | `BackupHangTest`（21 個：取消永不返回、且 `close` 與 `read` 共用同一把鎖的串流，呼叫端仍會解除，該讀取仍卡住時第二次 exclusive 仍進得去；staging 之後銷毀金鑰世代則拒絕套用；open 與 apply 不在 main 上跑；兩條卡住的串流之後再重試不會再排入被堵住的 close；永不返回的匯出寫入不佔住 exclusive；取消其中一條卡住的匯入不會關掉另一條串流；staging 之後與 apply 之中 abort 都不會讓寫入落地、並回報金庫沒有變更；提交後 Job.cancel 仍回報還原完成；永不返回的匯入／匯出 `open` 不佔住 exclusive；Stop 之後才開啟的目的地不會被寫入；Stop 之後才開啟的匯入不會套用；只有 Job.cancel、沒有 abort 時遲到的目的地也不會被寫入；只有 Job.cancel、沒有 abort 時遲到的匯入也不會套用；close 拋錯是 Failed(IO) 不是 Ok；卡住的 close 不報 Ok 也不佔住 exclusive；取消匯出 B 不會拿到匯出 A 的 Ok，且 B 遲到開啟的串流寫入為 0；兩個已放棄但仍卡住的 close 佔住 write slot 上限；第二次立即返回的 close 不會在第一次 close 結束前釋放 write slot；加密暫存檔完成後取消不留下 staging 檔）。不是在 exclusive 外包一層 `withTimeout` | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 真機測試 Settings 備份停止 | 透過設定頁的 abortBackup 在提交前後停止 | `SettingsBackupAbortTest`（4 個：提交後 Stop 顯示 Ok 且有一列，不是金庫未變更；套用前 Stop 顯示 ABORTED 且零列；SQL COMMIT 之後、Room 尚未返回交易時 Stop 仍顯示 Ok；加密暫存檔完成後 Stop 不留下 `backup-*.qibk`） | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 真機測試 備份錯誤分類 | 預期的 IO 仍是使用者看得到的結果；致命錯誤要穿過 worker | `BackupErrorClassificationTest`（4 個：匯出與套用的 `IOException` 仍是 IO 結果；`AssertionError` 以例外完成，而且 worker 會結束 deferred） | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 真機測試 還原拒絕 | 被拒絕的還原讓金庫逐位元組維持原樣 | `BackupRejectionTest`（7 個：錯的復原金鑰、翻轉一個密文位元組、正文被截斷的檔、標頭內被截斷的檔、根本不是備份的檔、沒有空間放媒體的金庫；每個會碰到的資料表的每一欄、以及每個媒體檔，在前後比對）。負對照：`BackupRoundTripTest` 的正常路徑 | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 真機測試 媒體複製與刪除競態 | 在連結交易前訊息已被刪的複製，不留下任何東西 | `MediaDeletionRaceTest`（2 個：在 copier 讀列與其交易之間刪掉訊息，不留 blob 列、孤兒或檔案；同一份複製在訊息仍在時會連結 blob 並保留其檔）。負對照：拿掉 `MediaCopier.store` 的 `!= 1` 檢查 | `./gradlew :platform:media:connectedDebugAndroidTest` |
| 實機 Compose 語意 | 螢幕閱讀器實際唸到的訊息列 | `MessageBubbleSemanticsTest`（5 項：群組對話中，合併樹裡恰好有一個節點同時帶著發送者與內文、發送者只被讀出一次而非兩次——反向控制斷言它們在未合併樹裡是兩個 `Text`，所以那個命中是合併真的在作用，不是剛好同一個 composable；被截短的內文帶著截短標籤、完整的內文沒有，標籤字串從字串目錄讀出而非寫死，因為畫面上只有那一個標籤會說「存下來的內文不是全部」） | `ANDROID_SERIAL=<模擬器> ./gradlew :feature:conversation:connectedDebugAndroidTest` |
| 擷取頁面 | 協調器拒絕的來源變更會到達使用者 | `HealthViewModelTest`（12 個，JVM：打不開的金庫會連同重試與重新開始一起顯示，即使金庫的讀取都沒有回應；金庫回應之前不會說存取權已關閉；從系統設定回來後電池警告會消失；已知 adapter 預設 `SYNTHETIC_ONLY`、未知套件是 `UNTESTED`；結清回滾會被呈現、以 App 名稱命名、並分類為結清；被拒絕的移除亦同；被拒絕的暫停是回滾而非結清；已提交但讀不回來源清單的變更不是回滾；鎖定的金庫是鎖定情況；未分類的例外不會變成回滾；成功的變更什麼都不說、已關閉的失敗保持關閉；取消絕不會被當成拒絕回報）、`PolicyFailureDialogTest`（7 個，實機，說明文字可以捲動，字串從資源讀出：結清、回滾、未分類、已提交未重載與鎖定各自只顯示自己的內文，未分類與已提交未重載不使用回滾文案，OK 會關閉） | `./gradlew :feature:health:testDebugUnitTest` · `./gradlew :feature:health:connectedDebugAndroidTest` |
| 來源分級標籤 | 畫面上的分級文字，不是「有版本化 adapter」；窄的擷取頁來源列看得到整句標籤 | `SourceVerificationTagSemanticsTest`（5 個：`SYNTHETIC_ONLY` 顯示「僅合成測試」，不是已驗證、也不是「有版本化 adapter」；`REAL_DEVICE_PASSED` 顯示「真機已驗證」；`UNTESTED` 顯示「未經測試解析器」；`aSourceRowOnANarrowPhoneShowsTheWholeTierLabel` 在 360dp 寬的來源列上要求標籤顯示、第 0 行沒有省略號（`isLineEllipsized`），而且整列合併後的節點要在 state description 帶著分級，讓 TalkBack 在該列的控制項之前唸出——舊的 Row 版面在 `assertIsDisplayed` 失敗，supporting 槽裡的 FlowRow 在省略號斷言失敗，拿掉 state description 的版本在朗讀斷言失敗；可見的標籤是一個合併後對無障礙隱藏的節點，所以 TalkBack 不會在控制項之後再唸一次分級——只隱藏父節點而不合併的版本在這項斷言失敗；新增來源表對 WhatsApp 顯示僅合成、只對真機分級顯示已驗證）、`SourcesStepSemanticsTest`（2 個：WhatsApp 是僅合成、debug 發布器是真機已驗證、自訂 App 是未經測試；整列就是一個勾選框，念得出 App 名稱，沒安裝的 App 不能勾，也不會念出圖示上的字母或把名稱念兩次）、`StepButtonsTest`（1 個：測試失敗後，360dp 寬、字級 1.3 時三個按鈕都在畫面上且文字完整）、`feature:conversation` 的 `ConversationTitleTest`（1 個：字級 2.0 時，360dp 手機的標題列顯示完整人名）與 `CopyTextStyleTest`（3 個：大字時只斷我們自己的長字，副本內容不斷；文字依 App 的語言排版） | `ANDROID_SERIAL=<模擬器> ./gradlew :feature:health:connectedDebugAndroidTest :feature:onboarding:connectedDebugAndroidTest` |
| 真機測試（instrumented）加密 | 在真實檔案系統上的持久化金鑰寫入；KEK 建立競態 | `WrappedSecretFileTest`（資料 fsync → 更名 → 對目錄執行 `Os.fsync`；只建立一次、讀回、巢狀目錄）、`KeystoreWrapperTest`（全新 alias 下三把 secret 並行建立、五輪：只有一把 KEK，新的 wrapper 都能讀回） | `./gradlew :platform:crypto:connectedDebugAndroidTest` |
| 加密 | RFC 5869 測試向量、codec 來回轉換 | `HkdfTest`（3 個）、`RecoveryKeyCodecTest`（4 個：也接受由右至左鍵盤的數字與標記）、真機測試 `RecoveryKeyTextTest`（3 個：200 把隨機金鑰在阿拉伯文欄位裡讀起來與輸入時相同；阿拉伯文介面顯示的金鑰與英文介面完全一樣；沒有一組會被拆到兩行） | `./gradlew :platform:backup:testDebugUnitTest :platform:crypto:testDebugUnitTest :feature:settings:connectedDebugAndroidTest` |
| 備份 staging | 還原讀取器的格式與上限強制 | `BackupStagerTest`（21 個測試：manifest 必須在第一筆、重複 manifest、不支援的版本、end 之後仍有資料、計數不符、每一項大小上限、未知記錄型別；接受 CRLF 記錄分隔）、`BackupStagingBoundsTest`（10 個：空的媒體 payload 不能讓過大的 mime 類型逃過文字預算；小筆媒體的中繼資料會累計到同一個文字預算；base64 payload 用另一個位元組預算；裸 CR 被拒絕、JSON 跳脫的 CR 保留；end 之後單獨的 CR、以及只有 CR 的填充，都會被拒絕；LF 與 CRLF 在行上限上仍接受一筆記錄；最後一筆沒有換行仍接受；CRLF 前瞻時的讀取失敗會原樣傳出） | `./gradlew :platform:backup:testDebugUnitTest` |
| 媒體管線 | `content://` 讀取的失敗對應，不需裝置 | `MediaReadTest`（10 項：provider 已消失時拿不到串流是「連結已失效」，絕不是「太大」；只有超過上限才叫太大；授權被撤銷是拒絕；檔案不存在是連結已失效；讀到一半斷掉是失敗而不是半份副本；空內容是連結已失效；讀得到的位元組完整回傳；provider 永不回應時必須放棄而不是把呼叫端卡住；那個讀取還卡著時呼叫端就要被釋放，這樣 join 它的人——獨佔維護作業——才不會被擋住；被取消的呼叫端維持取消，不會變成失敗的副本） | `./gradlew :platform:media:testDebugUnitTest` |
| 擷取協調器 | 以 mock repository 驗證 commit 圍籬、冷啟動與維護 | `CaptureCoordinatorTest`（93 個測試：暫停在重新啟動與更新後仍然有效、在 listener 連上之前就會顯示，「刪除所有資料」會結束它、其他維護不會；讀回暫停狀態期間到達的內容未讀即丟棄；期間做的決定優先；連到鎖定金庫、或連事件與損失紀錄都寫不進去的 listener 不會顯示為已連線；已接受事件的 parser 例外會記一筆有界 `PARSE_FAILED` 缺口並把 journal 標成 `FAILED`、不 commit；取消會傳播且不記缺口；缺口寫不進去時該列延後、不標 `FAILED`；`AssertionError` 不是終結失敗；200 筆壞列之後的下一列仍在同一趟 replay commit，199 是本來就放得下的對照，缺口失敗但延後成功時仍會走到那一列，延後也失敗時保留 payload 與額度並有界退出；加上原本的 77 個：鎖定缺口寫入尚未返回時到達的 Ready 不會丟掉它；加上原本的 76 個：結清拒絕寫入是結清拒絕、已提交但重載失敗不是回滾、鎖定的金庫不會被包成拒絕變更；加上原本的 73 個：解析前就被丟棄的訊息會記為缺口，即使緊接著的 ingest 成功提交了倖存的訊息、InboxStyle 放不下的行是缺口而非內文被截短、其負向控制是「只被截短文字的訊息不算缺口」；該筆遺失寫在接受事件的同一個 transaction 內，因此 journal already 持有的事件不會二次記錄、重播待處理列也不會再記一次；0.1.3 以前留下的待處理列,其被丟棄的行無論重播幾次都只結清一次,同一批舊旗標若只可能代表整則訊息被丟棄也會結清,若同樣可能只是某則被截短則不動它,隨來源一起被丟棄的列則在 payload 還讀得到時結清；journal 與其後備缺口都寫不進去的損失會被保留,於下一件證明金庫可寫的事情發生時寫出——policy 載入,或僅僅是下一個被接受的事件（完全沒有 policy 變更）；把來源旗標設成它已經是的值不會產生第二個缺口、移除來源會關閉它留下的未結束缺口並在同時刪除資料時抹去其名稱、舊版留下的與自身政策矛盾的未結束缺口會在政策載入時被關閉、暫停後再關閉又開啟的來源仍保有「暫停中」缺口(在已關閉狀態下被暫停者亦然)；暫停後丟棄排隊事件、恢復時輪換 generation 與 session、來源清單載入後丟棄非來源套件、取消會傳播；等鎖期間被停用的來源事件永不寫入 journal、接受與 commit 之間的暫停讓事件維持 PENDING、暫停時不重播且恢復後重播、重播會丟棄來源已停用的列、維護執行會丟棄佇列並記錄精確缺口、每次維護都記錄自己的缺口；policy 未知前通知被原封不動地保留、只有來源會被建立 snapshot，金庫打不開時保留的通知被原封丟棄並記錄有界缺口；還在 copier 手上的 bitmap 仍計入佇列上限；保留緩衝溢位會記錄丟棄並只留下來源；journal 寫入拋例外會記為缺口；金庫鎖定期間無法記錄的冷啟動遺失與管線鎖定會在金庫開啟後補記為有界缺口；補記失敗的遺失會保留到下一次 policy 載入再寫、policy 載入後才落地的缺口列會立刻關閉、跨越斷線仍被保留的通知會得到自己的缺口，但來源已暫停或 resync 已再次擷取時不記；落在補記與旗標翻轉之間的缺口列由 policy 載入關閉；寫入失敗的溢位缺口會保留到下一次 policy 載入再寫；同 key 但 post 時間較舊的過期副本是獨立的遺失；釋放途中的斷線會給較晚的通知自己的缺口、而不是讓它被自己抑制；從未啟用的 app 只會被讀取套件名稱；金庫拒絕寫入的結清會讓該列進入延後狀態、不再佔住頁面，兩百列這樣的列不再餓死第二百零一列，同一輪裡第二個來源的列也不會被餓死，而且完全不消耗任何 commit 額度；延後的列由下一次「寫出了缺口的接受」重試，反向控制是一次沒有寫出缺口的接受；被停用或移除丟棄之前，延後的列仍然會先結清；隨來源一起移除的待處理列，也會趁 payload 還讀得到時先結清——`removeSource` 先前完全沒有這條測試；沒有取得任何東西的認領會說明它找到的是四種情況中的哪一種，因此被另一趟 pass 延後的列，不會再因為一個「本來代表缺口已寫入」的 `false` 而被 commit；replay 之間會合流，同時到達的兩個觸發只會跑一趟，不會有兩趟 pass 同時持有重疊的頁；比一整趟 pass 還長的失敗前綴，不再讓後面的列永遠讀不到（頁大小與輪數上限由測試設定）；連延後都寫不進去的 replay 不會宣稱自己有進展；超過一頁的來源，其待處理列會在停用前全部結清；parser 證明被整列切掉的那一列會以缺口交給 commit，切在最後一列內部的情況是它的對照；commit 額度用盡的列會被放棄並把整個事件的損失記錄一次，紀錄被拒絕時它會被停放而後面的列仍被走到，既記不了也停不了的列不算進展，現場入口交出的紀錄與重播入口相同；正在跑的 pass 被取消時抵達的請求仍會被服務，遇到維護進行中的請求會保留給維護結束，關掉一個來源只恢復那個來源的延後列，一次延後只武裝一次重試、不論之後有幾次缺口寫入成功） | `./gradlew :platform:capture:testDebugUnitTest` |
| 儲存層邏輯（JVM） | 維護閘門順序、重設失敗分支、抑制規則 | `VaultMaintenanceTest`（5 個：work 正常執行並回傳；exclusive 進行中被拒絕；exclusive 會取消並等待進行中的 work；listener 即使在瞬間完成的 exclusive 也恰好各看到一次開始／結束；exclusive 之間與 pipeline 鎖持有者互相序列化）、`VaultRepositoryTest`（3 個：資料庫／媒體刪不掉時指出步驟、保留金鑰並重開金庫；正常路徑）、`SuppressionRuleTest`（4 個） | `./gradlew :platform:storage:testDebugUnitTest` |
| 收件匣狀態 | 沒選 App、全部暫停、空的、鎖定，四種要分清楚 | `InboxViewModelTest`（5 個，JVM：已選但暫停的 App 不等於沒選 App；打不開的金庫會結束載入並顯示為鎖定）、真機測試 `InboxListTest`（3 個：打不開或還在開啟的金庫不會說成空的；打得開但沒有副本的才是） | `./gradlew :feature:inbox:testDebugUnitTest :feature:inbox:connectedDebugAndroidTest` |
| 收件匣到期時鐘（JVM） | 沒有資料庫寫入時，時鐘跨過到期會重新綁定查詢 | `InboxVisibilityTest`（4 個：閒置的時鐘取樣不會重新綁定收件匣查詢；時鐘向前跳會收掉已過的到期邊界、向後修正會重新打開可見性，且剛好等於到期時間算已到期；新插入的更早到期不用等到舊邊界；明確 tick 重設排程，收集端回來時取當下時間） | `./gradlew :platform:storage:testDebugUnitTest` |
| App 鎖 | 什麼時候鎖、用什麼打開、打開前畫面上什麼都沒有 | `LockStateTest`（8，JVM：從未離開、15 秒內、更久、時鐘倒退、停在 PIN 頁的時間、各 Android 版本的驗證方式）。在真正的 App 裡以真實 PIN 執行的真機測試：`AppLockTest`（6：離開 18 秒後會詢問，任何視窗都沒有對話名稱；拒絕後維持鎖定；停在 PIN 頁 18 秒或旋轉手機都不會再問一次；沒有螢幕鎖就不能開啟；之後移除螢幕鎖會直接開啟並說明）、`PagesUnderLockTest`（2：開著的對話保持原位置；備份與還原各在系統檔案選擇器停留 18 秒）。需要 Android 的 `locksettings`，所以只能用模擬器 | `./gradlew :app:connectedDebugAndroidTest` |
| 備份與啟動它的頁面 | 頁面離開後繼續、會說明結果、不留下半個檔案；兩邊計數相同 | 真機測試 `BackupOutlivesThePageTest`（8：也包括「刪除所有資料」時雲端資料夾一直不回應）、`BackupVerdictTest`（5，JVM：每個上限的少一、剛好、多一） | `./gradlew :platform:backup:connectedDebugAndroidTest` |
| 變更保留期限 | 變長會套用到已存的副本，變短會先詢問 | 真機測試 `RetentionPeriodTest`（6）、`RetentionChoiceTest`（3）、`SettingsViewModelTest`（7，JVM） | `./gradlew :platform:storage:connectedDebugAndroidTest` |
| 什麼才算沒存到 | 有對話能解釋的群組摘要不算遺失，兩種順序都一樣；一個中斷的 session 只有一個缺口 | 真機測試 `SummaryLossTest`（7）、`RestartGapTest`（2）、`RisesSettledTest`（3，JVM） | 同上 |
| 打不開的金庫 | 會自動再試；每種失敗有自己的說明；重新開始要輸入指定的字 | `VaultProblemTest`（5，JVM）、真機測試 `VaultRetryTest`（5：也包括重試剛好落在重設「檔案已刪、金鑰還沒銷毀」之間時，什麼都不會打開）、`VaultLockedCardTest`（6） | 同上 |
| 隱私權政策、授權與更新說明 | App、網頁和 `PRIVACY.md` 同一個來源；App 的授權頁就是 `NOTICE`，一字不漏；每個版本的更新說明 | `NoticeTest`（2，JVM）、`tools/tests/test_release_texts.py`（7）、`tools/check-strings.py`、真機測試 `PrivacyPolicyDirectionTest`（1：阿拉伯文介面裡的英文內容由左到右排）| `python3 -m unittest discover -s tools/tests -p 'test_*.py'` |
| 搜尋／對話 ViewModel | 以 mock repository 驗證鎖定與開啟中的金庫 | `SearchViewModelTest`（16 個：兩個日期不論先選哪個都完整搜尋頭尾兩天；從對話開啟的搜尋每一頁都留在該對話；長文深處的命中從它前面不遠的單字開始顯示；鎖定時顯示鎖定且不執行查詢；開啟中輸入的查詢在就緒後執行、重試解鎖後再執行一次；整頁塞滿時保留 cursor，所以標頭永遠不會把它講成總數；一頁一個都驗不出來時仍保留 cursor，因為空頁代表候選掃描預算用盡、不是索引已到底；查詢變更時仍在飛行中的那一頁會被丟棄，不會貼到別人的結果後面；新查詢絕不會帶上一次搜尋的 cursor（mixed-cursor 表）；過期的 load-more 不得解開較新頁的 in-flight 旗標（stale-unlock 表）；A→B→A 只套用後面那次 A 的頁；debounce 期間切來源會作廢 cursor；第一頁與下一頁亂序完成時仍是同一 session 的前綴；repository 丟出例外是失敗搜尋可重試，不是空成功；載入下一頁失敗時顯示錯誤，重試會從保留的 cursor 接續載入；CancellationException 不會變成空成功）、`ConversationViewModelTest`（3 個：開啟中維持載入、鎖定顯示鎖定、就緒顯示列；匯出只含這個對話，按第二次不會再開始一次；存檔時間只有和訊息時間不同時才顯示） | `./gradlew :feature:search:testDebugUnitTest :feature:conversation:testDebugUnitTest` |
| Onboarding 判定 | 擷取測試可以被稱為成功的條件，使用 mock 的 repository | `OnboardingViewModelTest`（17 項：儲存失敗、重試、取消、重複點按、中斷後重啟與金庫鎖定時的復原。完成後下一次初次設定從第一步開始，完成前旋轉螢幕則留在原步驟；金庫裡本來就有訊息不會讓測試通過；三則中擷取到一則不算成功；三則全到才算成功且絕不同時被判為失敗；副本一直沒到會被回報為失敗而不是一直轉；副本晚到算成功，不是逾時失敗；重試會取消先前的等待，因此第一個計時器不會把第二次送出判成失敗；已知 adapter 是 `SYNTHETIC_ONLY`，絕不是 `REAL_DEVICE_PASSED`） | `./gradlew :feature:onboarding:testDebugUnitTest` |
| 分析 ViewModel | 以 mock repository 驗證活動頁的狀態規則 | `AnalyticsViewModelTest`（8 個測試：首份報表不在收集端的執行緒計算、切換期間顯示乾淨的載入佔位（不帶上一期間的截斷標籤）、資料庫變動時安靜重算不顯示載入、金庫鎖定時顯示鎖定並在解鎖後恢復、頁面開著時鎖定再解鎖且計數不變也會恢復、開啟中維持載入直到就緒、計數查詢失敗不會卡在載入、查詢失敗會把報表標示為可能不完整）、真機測試 `BestTimeRowTest`（1 個：西班牙文加最大字體時，對話名稱仍保有時間旁邊的位置） | `./gradlew :feature:analytics:testDebugUnitTest :feature:analytics:connectedDebugAndroidTest` |

## 真實來源相容性流程（Issue #22，RS-02）

以下是未來 L3 查核的流程定義，不是執行證據，也不是已經跑過的測試。只能使用兩個知情同意的測試帳號與
合成標記文字。在 `COMPATIBILITY.md` 尚未加入該來源精確版本與情境的證據紀錄前，結果一律是 `UNVERIFIED`。

| ID | 情境與流程 | 預期結果（含不確定性） | 唯讀來源檢查 |
| --- | --- | --- | --- |
| `T001` | 私訊：開啟預覽，由第二個帳號傳送 `T001 alpha`，只在靜讀開啟存下的副本。 | 靜讀應只存一次通知可見的發送者與標記；來源未提供的身分信心與欄位維持 `UNKNOWN`；留下證據紀錄前為 `UNVERIFIED`。 | 開啟副本不得標記來源聊天室已讀、清除其通知、回覆或以其他方式操作來源。 |
| `T004` | 貼圖／媒體：傳送以歷史標記 `T004 sticker` 識別的貼圖；若來源支援，再傳一張合成圖片，分別記錄通知列實際暴露的內容。 | 保留通知可見文字，或在可取得時保留佔位／本機副本；媒體位元組、說明與類型可能缺少或為 `UNKNOWN`；留下證據紀錄前為 `UNVERIFIED`。 | 開啟任一副本不得標記來源聊天室已讀、清除通知、透過來源 App 下載媒體或以其他方式操作來源。 |
| `T016` | 群組與堆疊通知：由另一個知情同意的測試帳號在合成群組中傳送 `T016 alpha`、`T016 beta`（只有來源 App 要求時，才加入其他知情同意的合成測試帳號成員），使來源貼出群組通知。不要開啟或清除該通知，再於第二個不同的合成對話（私訊或另一個合成群組）傳送 `T016 gamma`，讓兩個不同的合成對話通知同時保持作用中，使來源在支援時形成堆疊／摘要通知。 | 存下每一個通知可見列，不得捏造隱藏列；來源省略的發送者／聊天室身分或列維持 `UNKNOWN`，可證明遺失時誠實標示缺口／截短；結果為 `UNVERIFIED`。 | 開啟群組／堆疊副本不得標記任何來源聊天室已讀、清除通知、回覆或以其他方式操作來源。 |
| `T017` | 相同文字重複傳送：把 `T017 same` 當成兩則不同私訊傳送，並保留兩個來源 post 足夠久以觀察通知更新。 | 來源有證據證明兩則不同時保留兩則；否則保留 `AMBIGUOUS_REPEAT`／`UNKNOWN` 結果，不武斷判為重複或合併；結果為 `UNVERIFIED`。 | 開啟任一副本不得標記來源聊天室已讀、清除任一通知、回覆或以其他方式操作來源。 |
| `T045` | 關閉預覽：在來源 App 或 Android 關閉訊息預覽，傳送 `T045 preview off`，只記錄 listener 實際看見的佔位內容。 | 只存通知暴露的內容並標示疑似預覽受限；遮蔽由 Android 或來源 App 造成仍為 `UNKNOWN`；結果為 `UNVERIFIED`。 | 開啟受限副本不得標記來源聊天室已讀、揭露／抓取隱藏文字、清除通知或以其他方式操作來源。 |

## 計畫所引用的情境編號（已實作成測試的子集）

| 計畫範例（§7.2） | 測試 |
| --- | --- |
| `[A] → [A,B] → [A,B,C]` ⇒ A B C | `ReconcilerTest` "yields exactly A B C" |
| 只有 `[A,B,C]` ⇒ 三則訊息 | "stores all three, not just C" |
| `[A,B,C] → [B,C,D]` ⇒ A B C D | "keeps A B C D" |
| `[好(id=1), 好(id=2)]` ⇒ 兩則 | "are two messages" |
| `[好(?)] → [好(?)]` ⇒ 可能重複 | "is an ambiguous observation" |
| `[A,B,C]` 之後收到舊的 `[A]` ⇒ 保留 B C | "does not delete B C" |
| 已關閉的 `[A,B,C]` → `[C]`（新的發布）→ `[B,C,D]` ⇒ B C 為已知，只有 D 是新的 | `ReconcilerAmbiguousKeepTest` |

## 示範模式（僅 debug 版本）

`DemoDataRepository`（`platform:storage`）會在資料庫中填入明顯屬於合成的內容，讓 app 不必暴露任何真實
通知就能展示、走查與截圖。它會寫入三個以 `demo.quietinbox.` 為前綴的虛構來源、八個虛構對話（雙語標題、
一個置頂、一個封存、涵蓋三種身分可信度），以及約 130 則分布在最近 30 天、以晚間為高峰的訊息，另外還有
一個已結束的擷取工作階段、兩段中斷區間、三筆診斷事件與兩筆僅摘要觀測。刻意包含的項目：一組
`AMBIGUOUS_REPEAT` 與其觀測連結、一則帶有前一版內容的修訂訊息、一張 `PLACEHOLDER_ONLY` 圖片、一則預覽
受限的內容、自己發出的訊息、長文、emoji 與 URL，讓介面上每個誠實標籤都有對應的資料列。資料列的形狀完全
比照 `IngestRepository.commit`（相同的 fingerprint、排序鍵規則與搜尋斷詞），因此示範走的是真正的讀取路徑。

其中沒有任何真實成分：所有姓名、群組、品牌與 App 都是虛構的，也從未讀取任何來源通知。

- 從 adb 觸發（僅 debug APK；receiver 位於 `app/src/debug`）：
  ```bash
  adb shell am broadcast -a dev.quietinbox.debug.DEMO --es op seed \
      -n dev.quietinbox.app.debug/dev.quietinbox.debug.DemoReceiver
  adb shell am broadcast -a dev.quietinbox.debug.DEMO --es op clear \
      -n dev.quietinbox.app.debug/dev.quietinbox.debug.DemoReceiver
  ```
- 從 app 觸發：設定 → 開發者 →「填入示範資料」／「移除示範資料」。此區塊只有在注入的 `BuildInfo.debug`
  為 true 時才會繪製，因此在 release 版本中並不存在。
- `seed()` 具有冪等性（會先清除），`clear()` 只依示範標記刪除 —— `demo.quietinbox.` 套件前綴與 `demo-`
  擷取世代 —— 已擷取的副本不受影響。沒有 schema 變更：只新增查詢，不新增資料表或欄位。
- 截圖工具：`tools/demo-screenshots.sh <adb-serial> <商店語言> <out-dir>`（`fastlane/metadata/android` 的 15 個資料夾之一）會安裝 debug APK、清除 app
  資料、授予監聽器與 `POST_NOTIFICATIONS`、以雙語按鈕文字走完引導流程、寫入示範資料並拍攝
  `1_inbox.png … 7_inbox_dark.png`。請使用模擬器：在真機上監聽器會把使用者自己的通知複製進 debug 資料庫。Android 13 以上鍵盤會跟著 App 語言走，所以工具在啟動 App 前先停用預設輸入法、之後還原，等輸入法穩定後一次一個字鍵入查詢、以 ENTER（單行欄位的 Done 動作；搜尋是即時的，沒有送出）收起輸入法，並在搜尋欄沒有顯示該字串或輸入法仍顯示時拒絕拍搜尋頁；每張截圖至少 80 KB（以 1080×2400 的 `QuietInbox_Phone` 校準），對話頁截圖在窄版面會等到釘選標題出現且底部導覽列消失（等不到就整個 run 失敗），App 語言在任何會啟動程序的指令之前就設定並確認（啟動前再把程序停掉一次），寫入示範資料的廣播會明確指定語言（`--es lang`），而非英文語系若在收件匣、對話、活動或擷取頁的 App 節點看到英文的 AM/PM 時間或月份就拒絕拍照——那是程序語言落後於 App 語言的徵兆（偵測器假設裝置語言為英文，而英文 run 會證明它仍能咬到自己收件匣的時鐘）。
  有好幾道關卡決定一個檔案到底寫不寫得出來。**畫面上必須真的是這個 App**：每次拍照前，UI dump 裡一定要有屬於
  `dev.quietinbox.app.debug` 的節點。**導覽 tap 必須真的生效**：tap 最多重送五次，而且要看到被點的項目變成選取狀態
  （屬於 App、標著 `selected`、位在導覽帶內、且涵蓋該標籤的節點）才算過，否則整個 run 失敗——證明 App 在畫面上，
  不等於證明在對的那一頁。**深色截圖必須真的是深色**：切不到夜間模式就讓 run 失敗。UI dump 本身也會重試，因為
  現在每一張截圖都要靠它。第一批平板截圖缺的就是前兩道。少了前兩道，
  第一批平板截圖拍到的是桌布與系統設定，而且大小下限還放行了（一張桌布可以壓到 3.3 MB）。**兩種版面都支援，而且分兩個斷點**：
  工具會讀出視窗寬度（dp），≥ 600dp 點左側導覽 rail，未達則點底部導覽列；另外，只有 ≥ 840dp 時對話才會開在
  收件匣旁邊，此時「就緒」的定義改成釘選標題同時出現兩次（清單列與細節標題列），而且不送 BACK——rail 從來沒有
  離開過。600–839dp 之間是「有 rail、但對話獨佔畫面」，正是 App 自己曾經判斷錯誤的那一段（FT-02），所以工具
  把這兩個判斷分開。
  平板截圖放在 `docs/screenshots/tablet/<locale>/` 與 `fastlane/metadata/android/<locale>/images/tenInchScreenshots/`
  （目前是 en-US 與 zh-TW，在 `Foldable_Test`、2076×2152 上拍攝）。
- 覆蓋範圍：`DemoDataTest`（真機測試，`platform:storage`）寫入示範資料、驗證各畫面讀取的筆數與對話投影、
  確認重複寫入不會產生重複資料，接著清除並驗證不留下任何示範資料列。因為 SQLCipher 的原生函式庫無法在
  JVM 載入，此測試需在裝置上執行（`./gradlew :platform:storage:connectedDebugAndroidTest`）。

## 尚未涵蓋

- `feature/*` 中有 JVM 測試的 ViewModel 是 Analytics（8）、Health（12）、Search（16）、Onboarding（17）、
  Conversation（3）與 Inbox（5），其餘沒有。活動頁的「金庫已鎖定」狀態與「報表可能不完整」標籤有
  `AnalyticsViewModelTest` 涵蓋，但尚未在裝置上實際走過。測試 harness 不會取消
  `viewModelScope`（每個測試各自擁有 ViewModel）。

## 量化目標（計畫 §15）—— 狀態

所有數值目標（回呼 p95 < 10 ms、commit p95 < 500 ms、10 萬列資料上的搜尋 p95 < 300 ms、
72 小時 soak）都**尚未測量**。沒有執行過任何 benchmark 模組；計畫中的數值仍然是規劃門檻，不是結果。
