package dev.quietinbox.platform.storage.repo

/**
 * The demo conversations in English and in the ten languages added in 0.2.0, one line for one line in the order of
 * [DemoLocalisation]'s other maps. Every name is invented. `DemoWordsTest` counts the lines.
 */
internal object DemoWords {
    fun of(language: String, keys: Collection<String>): Map<String, String> =
        keys.zip(BY_LANGUAGE.getValue(language).trimIndent().lines()).toMap()

    /** The messages written in English that the store pictures show; the rest of them stays English. */
    val RECENT_KEYS = listOf(
        "On my way, give me ten minutes.",
        "I finished the draft last night — want to read it before the meeting?",
        "Weather looks terrible tomorrow, maybe we move the walk to Sunday.",
        "I pushed the fix; the flaky test is green on three runs now.",
        "Two options attached — I prefer the second one.",
    )

    /** [RECENT_KEYS] in [language]; empty for English and Chinese, where they are shown as written. */
    fun recent(language: String): Map<String, String> =
        RECENT[language]?.let { RECENT_KEYS.zip(it.trimIndent().lines()).toMap() }.orEmpty()

    val RECENT: Map<String, String> = mapOf(
        "ja" to """
            向かってるよ、あと10分。
            昨日の夜に下書きが終わったよ。会議の前に読む？
            明日は天気が悪そう。散歩は日曜にしようか？
            修正を入れました。不安定だったテストも3回続けて通っています。
            2案を添付しました。私は2つ目がいいと思います。
        """,
        "ko" to """
            가는 중이야, 10분만 기다려 줘.
            어젯밤에 초안 다 썼어. 회의 전에 읽어 볼래?
            내일 날씨가 안 좋을 것 같아. 산책은 일요일로 미룰까?
            수정 사항 올렸어요. 가끔 실패하던 테스트도 세 번 연속 통과했어요.
            두 가지 안을 첨부했어요. 저는 두 번째가 더 좋아요.
        """,
        "id" to """
            Aku di jalan, sepuluh menit lagi sampai.
            Drafnya selesai semalam. Mau baca sebelum meeting?
            Besok cuacanya kelihatan jelek. Jalan-jalannya kita geser ke Minggu?
            Perbaikannya sudah kukirim; tes yang sering gagal itu sudah tiga kali lolos.
            Kulampirkan dua pilihan. Aku lebih suka yang kedua.
        """,
        "vi" to """
            Mình đang trên đường, mười phút nữa tới.
            Tối qua mình viết xong bản nháp rồi. Bạn đọc trước cuộc họp nhé?
            Mai thời tiết có vẻ xấu, hay mình dời buổi đi dạo sang Chủ nhật?
            Mình đã đẩy bản sửa lên; bài kiểm thử hay lỗi đã qua ba lần liên tiếp.
            Mình gửi kèm hai phương án, mình thích cái thứ hai hơn.
        """,
        "th" to """
            กำลังไปนะ อีกสิบนาทีถึง
            เมื่อคืนเขียนร่างเสร็จแล้ว อยากอ่านก่อนประชุมไหม
            พรุ่งนี้อากาศน่าจะแย่ เลื่อนไปเดินเล่นวันอาทิตย์ดีไหม
            ส่งตัวแก้ขึ้นไปแล้ว เทสต์ที่ชอบล้มผ่านสามรอบติดแล้ว
            แนบมาให้สองแบบ เราชอบแบบที่สองมากกว่า
        """,
        "es" to """
            Voy de camino, dame diez minutos.
            Anoche terminé el borrador. ¿Quieres leerlo antes de la reunión?
            Mañana hará mal tiempo, ¿pasamos el paseo al domingo?
            Ya subí el arreglo; la prueba que fallaba a ratos ha pasado tres veces seguidas.
            Adjunto dos opciones; yo prefiero la segunda.
        """,
        "pt" to """
            Estou a caminho, me dá dez minutinhos.
            Terminei o rascunho ontem à noite. Quer ler antes da reunião?
            O tempo amanhã vai estar péssimo, passamos a caminhada para domingo?
            Já subi a correção; o teste que falhava às vezes passou três vezes seguidas.
            Seguem duas opções. Eu prefiro a segunda.
        """,
        "de" to """
            Bin unterwegs, gib mir zehn Minuten.
            Der Entwurf ist seit gestern Abend fertig. Willst du ihn vor dem Meeting lesen?
            Morgen wird das Wetter furchtbar. Verschieben wir den Spaziergang auf Sonntag?
            Der Fix ist drin; der wacklige Test lief jetzt dreimal durch.
            Zwei Varianten im Anhang. Mir gefällt die zweite besser.
        """,
        "fr" to """
            J’arrive, laisse-moi dix minutes.
            J’ai fini le brouillon hier soir. Tu veux le lire avant la réunion ?
            Il va faire un temps affreux demain, on décale la balade à dimanche ?
            J’ai poussé le correctif ; le test capricieux est passé trois fois de suite.
            Deux options en pièce jointe, je préfère la deuxième.
        """,
        "ru" to """
            Уже еду, буду через десять минут.
            Вчера вечером закончила черновик. Хочешь прочитать до встречи?
            Завтра погода ужасная. Может, перенесём прогулку на воскресенье?
            Исправление залито; капризный тест прошёл три раза подряд.
            Два варианта во вложении, мне больше нравится второй.
        """,
        "hi" to """
            रास्ते में हूं, बस दस मिनट।
            कल रात ड्राफ़्ट पूरा हो गया। मीटिंग से पहले एक बार देख लो?
            कल मौसम बहुत खराब लग रहा है, टहलने का प्लान रविवार को कर लें?
            सुधार डाल दिया है; बार-बार फ़ेल होने वाला टेस्ट लगातार तीन बार पास हुआ।
            दो विकल्प भेजे हैं, मुझे दूसरा ज़्यादा पसंद है।
        """,
        "ar" to """
            أنا في الطريق، أمهليني عشر دقائق.
            أنهيت المسودة ليلة أمس. هل تريد قراءتها قبل الاجتماع؟
            يبدو أن الطقس سيئ غدًا، ما رأيك أن نؤجل المشي إلى الأحد؟
            رفعت الإصلاح؛ والاختبار المتقلب نجح ثلاث مرات متتالية.
            أرفقت خيارين، وأفضّل الثاني.
        """,
    )

    /** The default store listing is English and is what most countries see. */
    private const val ENGLISH = """
        Me
        OK, I'll get back to you in a bit 👍
        Got it. I'll check once more later.
        Grabbing lunch first, I'll look after 🍜
        All done, have another look.
        Mia Lin
        Morning! Today's meeting moved to 3 pm ☕
        Just walked past that new bookshop. Shall we go this weekend? 📚
        I updated the calendar, can you see it?
        What do you want for dinner? I'm fine with anything 🍲
        Thanks for reading that document today, it helped a lot 🙏
        Remember the plan from last time? I think we should try a small version first instead of doing it all at once, so it's easier to change direction. What do you think?
        Wen Chen
        Done with work? Get home safe 🚲
        I'm off tomorrow. Call me if anything comes up.
        I put the file in the shared folder.
        The rain today is unreal ☔
        You have a new message
        Product Team
        Yaqi Wang
        Kevin Huang
        Standup starts in ten minutes ⏰
        The designs are updated. Please send feedback by tomorrow 🎨
        This week's numbers are a little better, but the sample is still small. Let's not conclude anything yet.
        Can someone review this small change? Only two lines 🙋
        I sorted the to-do list into three: must do, could do and won't do. The third one matters most, because once it's written down we stop discussing it again and again.
        Correction: release moved to Tuesday 10:00
        Release is Monday 10:00
        Design Review
        Leo Martin
        The spacing in version three looks much better ✨
        The font size is still a bit tight on small screens.
        Did the dark mode contrast pass?
        Family
        Mom
        Dad
        Sis
        Dinner is ready, come home soon 🍚
        Shall we go for a walk in the park on Sunday? 🌳
        There's still fruit in the fridge, don't forget 🍎
        The sunset is beautiful today 🌇
        I'll be home late next Wednesday, start without me.
        [Photo] Weekend at the beach 🌊
        Landlord
        The utility bill this month is $64. Please pay before the end of the month.
        The garbage truck now comes at 7:30 pm.
        Okay
        Book Club
        Emma Clarke
        This month's book is better than I expected 📖
        I don't quite agree with chapter three. What do you all think?
        Could someone pick up coffee on the way? ☕
        Old Classmates
        Class Rep
        Tina Wu
        The reunion is set for November for now 🎓
        I scanned the photos and will send them to the group later.
    """

    private const val INDONESIAN = """
        Aku
        Oke, nanti aku balas ya 👍
        Sudah kuterima. Nanti kucek sekali lagi.
        Aku makan dulu, habis itu kulihat 🍜
        Sudah beres, coba kamu cek lagi.
        Mia Lestari
        Pagi! Meeting hari ini diundur ke jam tiga sore ☕
        Tadi aku lewat toko buku yang baru buka. Akhir pekan ke sana, yuk? 📚
        Kalendernya sudah kuperbarui, jadwal meeting-nya kelihatan di kamu?
        Malam ini mau makan apa? Aku apa saja boleh 🍲
        Makasih ya sudah bantu baca dokumen itu, sangat membantu 🙏
        Ingat rencana yang waktu itu? Menurutku kita coba versi kecilnya dulu, jangan sekaligus semua, biar gampang kalau mau ganti arah. Gimana menurutmu?
        Wahyu Pratama
        Sudah pulang kerja? Hati-hati di jalan 🚲
        Besok aku cuti. Kalau ada apa-apa, telepon saja.
        Filenya kutaruh di folder bersama.
        Hujan hari ini deras banget ☔
        Anda memiliki pesan baru
        Tim Produk
        Yasmin Putri
        Kevin Hartono
        Standup mulai sepuluh menit lagi ⏰
        Desainnya sudah diperbarui. Tolong beri masukan sebelum besok 🎨
        Angka minggu ini sedikit lebih baik, tapi sampelnya masih kecil. Jangan disimpulkan dulu.
        Ada yang bisa review perubahan kecil ini sebelum meeting? Cuma dua baris 🙋
        Daftar tugasnya kubagi tiga: wajib, boleh, dan tidak dikerjakan. Yang ketiga justru paling penting, karena setelah ditulis kita tidak perlu membahasnya terus.
        Koreksi: rilis pindah ke Selasa depan pukul 10.00
        Rilisnya Senin depan pukul 10.00
        Tinjauan Desain
        Adi Nugroho
        Jarak di versi ketiga jauh lebih nyaman ✨
        Ukuran hurufnya masih agak sempit di layar kecil.
        Kontras mode gelapnya sudah lolos?
        Keluarga
        Ibu
        Ayah
        Kakak
        Makan malam sudah siap, pulang ya 🍚
        Hari Minggu jalan-jalan ke taman, yuk? 🌳
        Di kulkas masih ada buah, jangan lupa dimakan 🍎
        Matahari terbenamnya cantik sekali hari ini 🌇
        Rabu depan aku pulang agak malam, kalian makan duluan saja.
        [Foto] Akhir pekan di pantai 🌊
        Bapak Kos
        Listrik dan air bulan ini Rp412.000. Mohon dibayar sebelum akhir bulan.
        Jadwal truk sampah berubah jadi jam setengah delapan malam.
        Baik
        Klub Buku
        Rizky Ananda
        Buku bulan ini ternyata lebih seru dari dugaanku 📖
        Aku kurang setuju dengan bab tiga. Pendapat kalian bagaimana?
        Ada yang mau sekalian bawa kopi? ☕
        Alumni Kelas 3A
        Ketua Kelas
        Tiara Wulandari
        Reuninya kita rencanakan bulan November dulu ya 🎓
        Fotonya sudah kupindai, nanti kukirim ke grup.
    """

    private const val VIETNAMESE = """
        Tôi
        Ok, lát nữa mình trả lời nhé 👍
        Nhận được rồi. Lát mình kiểm tra lại lần nữa.
        Mình đi ăn đã, về rồi xem 🍜
        Xong rồi đó, bạn xem lại giúp mình.
        Nguyễn Minh Anh
        Chào buổi sáng! Cuộc họp hôm nay dời sang 3 giờ chiều nhé ☕
        Mình vừa đi ngang hiệu sách mới mở. Cuối tuần mình ghé thử nhé? 📚
        Mình cập nhật lịch cuộc họp rồi, bên bạn thấy chưa?
        Tối nay ăn gì? Mình ăn gì cũng được 🍲
        Cảm ơn bạn hôm nay đọc giúp mình tài liệu, đỡ được nhiều lắm 🙏
        Còn nhớ kế hoạch lần trước không? Mình nghĩ nên thử một bản nhỏ trước, đừng làm hết một lần, như vậy dễ đổi hướng hơn. Bạn thấy sao?
        Trần Đức Văn
        Tan làm chưa? Đi đường cẩn thận nhé 🚲
        Mai mình nghỉ phép, có gì thì gọi điện nhé.
        Mình để tệp đó trong thư mục chung rồi.
        Mưa hôm nay to khủng khiếp ☔
        Bạn có tin nhắn mới
        Nhóm Sản phẩm
        Phạm Thu Hà
        Lê Quang Huy
        Mười phút nữa họp đứng nhé ⏰
        Bản thiết kế đã cập nhật, mọi người góp ý trước ngày mai giúp mình 🎨
        Số liệu tuần này nhỉnh hơn tuần trước, nhưng mẫu còn nhỏ, đừng vội kết luận.
        Ai xem giúp thay đổi nhỏ này trước cuộc họp được không? Chỉ hai dòng 🙋
        Mình chia danh sách việc thành ba loại: phải làm, có thể làm và không làm. Loại thứ ba quan trọng nhất, vì viết ra rồi thì không phải bàn lại mãi.
        Đính chính: phát hành dời sang 10:00 thứ Ba tuần sau
        Phát hành lúc 10:00 thứ Hai tuần sau
        Duyệt thiết kế
        Hoàng Gia Bảo
        Khoảng cách ở bản thứ ba dễ nhìn hơn hẳn ✨
        Cỡ chữ trên màn hình nhỏ vẫn hơi chật.
        Độ tương phản của chế độ tối đạt chưa?
        Gia đình
        Mẹ
        Bố
        Chị gái
        Cơm tối xong rồi, về ăn nhé 🍚
        Chủ nhật cả nhà đi dạo công viên không? 🌳
        Trong tủ lạnh còn trái cây, nhớ ăn nhé 🍎
        Hoàng hôn hôm nay đẹp quá 🌇
        Thứ Tư tuần sau con về muộn, cả nhà ăn trước nhé.
        [Ảnh] Cuối tuần ở biển 🌊
        Chủ nhà
        Tiền điện nước tháng này là 640.000 đ, nhờ bạn trả trước cuối tháng.
        Giờ xe rác đổi sang 7 rưỡi tối rồi.
        Vâng
        Câu lạc bộ sách
        Đỗ Hải Nam
        Sách tháng này hay hơn mình tưởng 📖
        Mình không đồng ý lắm với chương ba, mọi người nghĩ sao?
        Ai tiện mua cà phê luôn không? ☕
        Lớp cũ 12A
        Lớp trưởng
        Vũ Ngọc Mai
        Họp lớp tạm chốt vào tháng Mười một nhé 🎓
        Mình quét ảnh xong rồi, lát gửi vào nhóm.
    """

    private const val THAI = """
        ฉัน
        โอเค เดี๋ยวตอบกลับนะ 👍
        ได้รับแล้ว เดี๋ยวเช็กอีกรอบ
        ขอไปกินข้าวก่อน กลับมาแล้วจะดูให้ 🍜
        จัดการเรียบร้อยแล้ว ลองดูอีกทีนะ
        มินตรา ใจดี
        อรุณสวัสดิ์! ประชุมวันนี้เลื่อนไปบ่ายสามนะ ☕
        เมื่อกี้เดินผ่านร้านหนังสือเปิดใหม่ สุดสัปดาห์นี้ไปดูกันไหม 📚
        อัปเดตปฏิทินแล้วนะ ฝั่งเธอเห็นไหม
        เย็นนี้อยากกินอะไร เราอะไรก็ได้ 🍲
        ขอบคุณที่ช่วยอ่านเอกสารให้วันนี้ ช่วยได้มากเลย 🙏
        จำแผนที่คุยกันครั้งก่อนได้ไหม เราว่าลองทำเวอร์ชันเล็กก่อนดีกว่า ไม่ต้องทำทั้งหมดทีเดียว จะได้ปรับทิศทางง่าย คิดว่าไง
        ธนวัฒน์ แสงทอง
        เลิกงานหรือยัง กลับดี ๆ นะ 🚲
        พรุ่งนี้เราลา มีอะไรโทรมาได้เลย
        ไฟล์นั้นวางไว้ในโฟลเดอร์ที่แชร์กันแล้ว
        ฝนวันนี้หนักมากจริง ๆ ☔
        คุณมีข้อความใหม่
        ทีมผลิตภัณฑ์
        ญาดา วงศ์ไทย
        กิตติ พงศ์สกุล
        อีกสิบนาทีเริ่มประชุมสั้นนะ ⏰
        อัปเดตแบบแล้ว รบกวนให้ความเห็นภายในพรุ่งนี้ 🎨
        ตัวเลขสัปดาห์นี้ดีขึ้นนิดหน่อย แต่กลุ่มตัวอย่างยังเล็ก อย่าเพิ่งสรุป
        ใครช่วยดูการแก้เล็ก ๆ นี้หน่อยได้ไหม แค่สองบรรทัด 🙋
        แบ่งรายการงานเป็นสามกลุ่ม ต้องทำ ทำก็ได้ และไม่ทำ กลุ่มที่สามสำคัญที่สุด เพราะเขียนไว้แล้วจะได้ไม่ต้องคุยเรื่องเดิมซ้ำ
        แก้ไข: เลื่อนวันเปิดตัวเป็นวันอังคารหน้า 10:00
        เปิดตัววันจันทร์หน้า 10:00
        ตรวจแบบ
        ชยพล เรืองศรี
        ระยะห่างในแบบที่สามดูสบายตาขึ้นเยอะ ✨
        ขนาดตัวอักษรบนจอเล็กยังแน่นไปหน่อย
        คอนทราสต์ของโหมดมืดผ่านหรือยัง
        ครอบครัว
        แม่
        พ่อ
        พี่สาว
        ข้าวเย็นเสร็จแล้ว กลับมากินนะ 🍚
        วันอาทิตย์ไปเดินเล่นที่สวนกันไหม 🌳
        ในตู้เย็นยังมีผลไม้ อย่าลืมกินนะ 🍎
        พระอาทิตย์ตกวันนี้สวยมาก 🌇
        พุธหน้าผมกลับดึกหน่อย กินกันก่อนได้เลย
        [รูปภาพ] สุดสัปดาห์ที่ทะเล 🌊
        เจ้าของบ้าน
        ค่าน้ำค่าไฟเดือนนี้ 1,240 บาท รบกวนจ่ายก่อนสิ้นเดือน
        รถขยะเปลี่ยนเวลาเป็นหนึ่งทุ่มครึ่งแล้วนะ
        ได้
        ชมรมหนังสือ
        ปกรณ์ ศรีสุข
        หนังสือเดือนนี้สนุกกว่าที่คิด 📖
        ไม่ค่อยเห็นด้วยกับบทที่สาม อยากฟังความเห็นทุกคน
        ใครจะแวะซื้อกาแฟมาด้วยไหม ☕
        เพื่อนเก่า ม.6/2
        หัวหน้าห้อง
        อรทัย บุญมา
        งานเลี้ยงรุ่นกำหนดไว้เดือนพฤศจิกายนก่อนนะ 🎓
        สแกนรูปเสร็จแล้ว เดี๋ยวส่งเข้ากลุ่ม
    """

    private const val SPANISH = """
        Yo
        Vale, te contesto en un rato 👍
        Recibido. Luego lo reviso otra vez.
        Voy a comer y a la vuelta lo miro 🍜
        Ya está hecho, échale un vistazo.
        Lucía Romero
        ¡Buenos días! La reunión de hoy pasa a las tres de la tarde ☕
        Acabo de pasar por la librería nueva. ¿Vamos el fin de semana? 📚
        Ya he puesto la reunión en el calendario, ¿la ves?
        ¿Qué te apetece cenar? A mí me da igual 🍲
        Gracias por leer hoy el documento, me has ayudado muchísimo 🙏
        ¿Te acuerdas del plan del otro día? Creo que podríamos probar primero una versión pequeña, sin hacerlo todo de golpe; así es más fácil cambiar de rumbo. ¿Qué te parece?
        Daniel Ortega
        ¿Ya has salido? Ten cuidado por el camino 🚲
        Mañana no trabajo. Si pasa algo, llámame.
        He dejado el archivo en la carpeta compartida.
        Vaya lluvia la de hoy ☔
        Tienes un mensaje nuevo
        Equipo de producto
        Clara Vidal
        Hugo Navarro
        La reunión rápida empieza en diez minutos ⏰
        El diseño está actualizado. ¿Me decís algo antes de mañana? 🎨
        Los números van algo mejor que la semana pasada, pero la muestra es pequeña. Mejor no sacar conclusiones.
        ¿Alguien puede revisar este cambio antes de la reunión? Son dos líneas 🙋
        He dividido la lista en tres: imprescindible, opcional y lo que no haremos. Lo tercero es lo más importante: una vez escrito, dejamos de discutirlo.
        Corrección: el lanzamiento pasa al martes a las 10:00
        El lanzamiento es el lunes a las 10:00
        Revisión de diseño
        Pablo Serrano
        El espaciado de la tercera versión se ve mucho mejor ✨
        En pantallas pequeñas la letra sigue algo apretada.
        ¿El modo oscuro ya cumple con el contraste?
        Familia
        Mamá
        Papá
        Mi hermana
        La cena está lista, ven a comer 🍚
        ¿Damos un paseo por el parque el domingo? 🌳
        Queda fruta en la nevera, no te olvides 🍎
        Qué atardecer tan bonito hoy 🌇
        El miércoles llego tarde, cenad sin mí.
        [Foto] Fin de semana en la playa 🌊
        Casero
        La luz y el agua de este mes son 62,40 €. Págalo antes de fin de mes, por favor.
        El camión de la basura pasa ahora a las siete y media.
        Vale
        Club de lectura
        Javier Molina
        El libro de este mes es mejor de lo que esperaba 📖
        No estoy muy de acuerdo con el capítulo tres. ¿Qué pensáis?
        ¿Alguien trae café de camino? ☕
        Antiguos alumnos
        Delegado
        Elena Campos
        La reunión de clase, de momento, en noviembre 🎓
        Ya he escaneado las fotos, luego las paso al grupo.
    """

    private val PORTUGUESE = """
        Eu
        Beleza, já te respondo 👍
        Recebi. Depois confiro mais uma vez.
        Vou almoçar e na volta eu vejo 🍜
        Já resolvi, dá uma olhada.
        Marina Alves
        Bom dia! A reunião de hoje passou para as três da tarde ☕
        Passei agora pela livraria nova. Vamos lá no fim de semana? 📚
        Coloquei a reunião na agenda, apareceu aí?
        O que você quer jantar? Por mim, qualquer coisa 🍲
        Obrigada por ler o documento hoje, ajudou demais 🙏
        Lembra daquele plano? Acho que dá para testar uma versão pequena primeiro, sem fazer tudo de uma vez; fica mais fácil mudar de rumo. O que você acha?
        Rafael Nunes
        Já saiu do trabalho? Cuidado no caminho 🚲
        Amanhã estou de folga. Qualquer coisa, me liga.
        Deixei o arquivo na pasta compartilhada.
        Que chuva foi essa hoje ☔
        Você tem uma nova mensagem
        Time de Produto
        Bianca Rocha
        Thiago Moreira
        A reunião rápida começa em dez minutos ⏰
        O layout foi atualizado. Mandem comentários até amanhã, por favor 🎨
        Os números desta semana melhoraram um pouco, mas a amostra é pequena. Nada de conclusões ainda.
        Alguém revisa essa mudança antes da reunião? São só duas linhas 🙋
        Dividi a lista em três: obrigatório, opcional e o que não vamos fazer. O terceiro é o mais importante: depois de escrito, ninguém precisa discutir de novo.
        Correção: o lançamento mudou para terça às 10:00
        O lançamento é na segunda às 10:00
        Revisão de design
        Lucas Teixeira
        O espaçamento da terceira versão ficou bem melhor ✨
        A letra ainda fica apertada em telas pequenas.
        O contraste do modo escuro já passou?
        Família
        Mãe
        Pai
        Minha irmã
        O jantar está pronto, vem comer 🍚
        Vamos passear no parque no domingo? 🌳
        Ainda tem fruta na geladeira, não esquece 🍎
        Que pôr do sol lindo hoje 🌇
        Quarta que vem chego mais tarde, podem jantar sem mim.
        [Foto] Fim de semana na praia 🌊
        Proprietário
        A conta de água e luz deste mês deu R${"$"} 184,90. Pague até o fim do mês, por favor.
        O caminhão do lixo agora passa às sete e meia da noite.
        Certo
        Clube do Livro
        Gustavo Pires
        O livro deste mês é melhor do que eu esperava 📖
        Não concordo muito com o capítulo três. O que vocês acham?
        Alguém traz café no caminho? ☕
        Turma de 2012
        Representante
        Larissa Dias
        A reunião da turma ficou para novembro, por enquanto 🎓
        Já digitalizei as fotos, depois mando no grupo.
    """

    private const val GERMAN = """
        Ich
        Okay, ich melde mich gleich 👍
        Angekommen. Ich schaue später noch mal drüber.
        Ich gehe kurz essen und schaue es mir danach an 🍜
        Ist erledigt, sieh es dir noch mal an.
        Mia Lindner
        Guten Morgen! Das Meeting ist heute erst um 15 Uhr ☕
        Ich bin gerade am neuen Buchladen vorbeigekommen. Gehen wir am Wochenende hin? 📚
        Das Meeting steht jetzt im Kalender, siehst du es?
        Was möchtest du zu Abend essen? Mir ist alles recht 🍲
        Danke fürs Lesen heute, das hat mir sehr geholfen 🙏
        Erinnerst du dich an den Plan von neulich? Ich würde erst eine kleine Version ausprobieren und nicht alles auf einmal machen, dann können wir leichter umsteuern. Was meinst du?
        Jonas Weber
        Schon Feierabend? Komm gut heim 🚲
        Morgen habe ich frei. Wenn etwas ist, ruf an.
        Die Datei liegt im gemeinsamen Ordner.
        Was für ein Regen heute ☔
        Du hast eine neue Nachricht
        Produktteam
        Lea Hoffmann
        Felix Brandt
        Das Kurz-Meeting beginnt in zehn Minuten ⏰
        Der Entwurf ist aktualisiert. Bitte gebt bis morgen Rückmeldung 🎨
        Die Zahlen sind etwas besser als letzte Woche, aber die Stichprobe ist klein. Bitte noch keine Schlüsse.
        Kann jemand vor dem Meeting diese Änderung prüfen? Nur zwei Zeilen 🙋
        Ich habe die Liste geteilt: muss sein, kann sein, machen wir nicht. Das Dritte ist das Wichtigste: Steht es einmal da, müssen wir nicht ständig neu darüber reden.
        Korrektur: Veröffentlichung erst am Dienstag um 10:00
        Veröffentlichung am Montag um 10:00
        Design-Runde
        Paul Neumann
        Die Abstände in Version drei wirken viel ruhiger ✨
        Auf kleinen Displays ist die Schrift noch etwas eng.
        Reicht der Kontrast im dunklen Modus?
        Familie
        Mama
        Papa
        Schwester
        Das Essen ist fertig, komm nach Hause 🍚
        Gehen wir am Sonntag im Park spazieren? 🌳
        Im Kühlschrank ist noch Obst, denk dran 🍎
        Was für ein schöner Sonnenuntergang 🌇
        Nächsten Mittwoch wird es später, esst ruhig schon.
        [Foto] Wochenende am Meer 🌊
        Vermieter
        Strom und Wasser machen diesen Monat 62,40 €. Bitte bis Monatsende überweisen.
        Die Müllabfuhr kommt jetzt um halb acht abends.
        Gut
        Lesekreis
        Simon Krüger
        Das Buch diesen Monat ist besser als gedacht 📖
        Kapitel drei überzeugt mich nicht. Was meint ihr?
        Bringt jemand Kaffee mit? ☕
        Abi-Jahrgang 2012
        Klassensprecherin
        Hanna Vogt
        Das Klassentreffen ist vorerst für November geplant 🎓
        Die Fotos sind gescannt, ich schicke sie später in die Gruppe.
    """

    private const val FRENCH = """
        Moi
        D’accord, je te réponds tout à l’heure 👍
        Bien reçu. Je revérifie plus tard.
        Je vais manger et je regarde en revenant 🍜
        C’est réglé, jette un œil.
        Camille Laurent
        Bonjour ! La réunion d’aujourd’hui est décalée à 15 h ☕
        Je viens de passer devant la nouvelle librairie. On y va ce week-end ? 📚
        J’ai mis la réunion dans l’agenda, tu la vois ?
        Tu veux manger quoi ce soir ? Tout me va 🍲
        Merci d’avoir relu le document aujourd’hui, tu m’as sauvé 🙏
        Tu te souviens du projet de l’autre jour ? On pourrait d’abord essayer une petite version, sans tout faire d’un coup : ce sera plus facile de changer de cap. Tu en penses quoi ?
        Julien Moreau
        Tu as fini le travail ? Fais attention sur la route 🚲
        Je suis en congé demain. S’il y a quelque chose, appelle-moi.
        J’ai mis le fichier dans le dossier partagé.
        Quelle pluie aujourd’hui ☔
        Vous avez un nouveau message
        Équipe produit
        Chloé Garnier
        Hugo Lefèvre
        La réunion express commence dans dix minutes ⏰
        La maquette est à jour. Vos retours avant demain, s’il vous plaît 🎨
        Les chiffres sont un peu meilleurs que la semaine dernière, mais l’échantillon est petit. Pas de conclusion trop vite.
        Quelqu’un peut relire ce petit changement avant la réunion ? Deux lignes 🙋
        J’ai trié la liste en trois : indispensable, facultatif, à ne pas faire. Le troisième est le plus important : une fois écrit, on n’en reparle plus sans arrêt.
        Correction : la sortie est décalée à mardi, 10 h
        La sortie est prévue lundi à 10 h
        Revue de design
        Antoine Mercier
        Les espacements de la version trois sont bien plus agréables ✨
        Sur les petits écrans, le texte est encore un peu serré.
        Le contraste du mode sombre est bon ?
        Famille
        Maman
        Papa
        Ma sœur
        Le dîner est prêt, rentre manger 🍚
        On va se promener au parc dimanche ? 🌳
        Il reste des fruits au frigo, pensez-y 🍎
        Quel beau coucher de soleil ce soir 🌇
        Mercredi prochain je rentre tard, mangez sans moi.
        [Photo] Week-end à la mer 🌊
        Propriétaire
        L’eau et l’électricité font 62,40 € ce mois-ci. À régler avant la fin du mois, merci.
        Le camion poubelle passe maintenant à 19 h 30.
        D’accord
        Club de lecture
        Nathan Roche
        Le livre du mois est meilleur que je ne pensais 📖
        Je ne suis pas trop d’accord avec le chapitre trois. Et vous ?
        Quelqu’un rapporte du café ? ☕
        Anciens de la terminale B
        Déléguée
        Manon Dubois
        La réunion des anciens est prévue en novembre pour l’instant 🎓
        J’ai scanné les photos, je les envoie au groupe plus tard.
    """

    private const val RUSSIAN = """
        Я
        Хорошо, отвечу чуть позже 👍
        Получил. Потом ещё раз проверю.
        Пойду поем, вернусь и посмотрю 🍜
        Уже готово, взгляни ещё раз.
        Мария Лебедева
        Доброе утро! Сегодняшняя встреча перенесена на три часа ☕
        Только что шла мимо нового книжного. Сходим на выходных? 📚
        Я обновила календарь, у тебя видно?
        Что хочешь на ужин? Мне всё подойдёт 🍲
        Спасибо, что прочитал документ, ты очень помог 🙏
        Помнишь план, о котором мы говорили? Давай сначала попробуем маленькую версию, а не всё сразу: так проще поменять направление. Что скажешь?
        Денис Воронов
        Уже закончил работу? Аккуратнее в дороге 🚲
        Завтра у меня выходной. Если что, звони.
        Файл лежит в общей папке.
        Ну и ливень сегодня ☔
        У вас новое сообщение
        Команда продукта
        Яна Соколова
        Кирилл Громов
        Короткая встреча начнётся через десять минут ⏰
        Макет обновлён, жду ваши замечания до завтра 🎨
        Цифры чуть лучше, чем на прошлой неделе, но выборка мала. Пока без выводов.
        Кто может проверить небольшое изменение? Там две строки 🙋
        Я разделила список на три части: обязательно, можно и не делаем. Третья важнее всего: когда это записано, не нужно каждый раз обсуждать заново.
        Поправка: выпуск перенесён на вторник, 10:00
        Выпуск в понедельник, 10:00
        Обзор дизайна
        Илья Орлов
        В третьей версии отступы смотрятся намного лучше ✨
        На маленьких экранах тексту всё ещё тесно.
        Контраст тёмной темы уже в норме?
        Семья
        Мама
        Папа
        Сестра
        Ужин готов, приходи есть 🍚
        Погуляем в парке в воскресенье? 🌳
        В холодильнике ещё есть фрукты, не забудь 🍎
        Какой сегодня красивый закат 🌇
        В следующую среду буду поздно, ужинайте без меня.
        [Фото] Выходные на море 🌊
        Хозяин квартиры
        За свет и воду в этом месяце 1 240 ₽. Оплатите, пожалуйста, до конца месяца.
        Мусор теперь вывозят в половине восьмого вечера.
        Хорошо
        Книжный клуб
        Артём Белов
        Книга этого месяца лучше, чем я ожидал 📖
        С третьей главой я не согласна. А вы что думаете?
        Кто-нибудь захватит кофе? ☕
        Одноклассники 11Б
        Староста
        Полина Зайцева
        Встречу класса пока назначили на ноябрь 🎓
        Фотографии отсканировал, позже пришлю в группу.
    """

    private const val HINDI = """
        मैं
        ठीक है, थोड़ी देर में जवाब देता हूँ 👍
        मिल गया। बाद में एक बार और देख लूँगा।
        पहले खाना खा लूँ, फिर देखता हूँ 🍜
        काम हो गया है, तुम भी एक बार देख लो।
        मीरा शर्मा
        सुप्रभात! आज की मीटिंग अब दोपहर तीन बजे है ☕
        अभी नई किताबों की दुकान के सामने से गुज़री। वीकेंड पर चलें? 📚
        मैंने कैलेंडर अपडेट कर दिया है, तुम्हें दिख रहा है?
        रात के खाने में क्या खाओगे? मुझे कुछ भी चलेगा 🍲
        आज दस्तावेज़ पढ़ने के लिए शुक्रिया, बहुत मदद हुई 🙏
        पिछली बार वाली योजना याद है? मुझे लगता है पहले एक छोटा रूप आज़माते हैं, सब एक साथ नहीं, ताकि दिशा बदलना आसान रहे। तुम क्या सोचते हो?
        विवेक चौहान
        ऑफ़िस से निकले? आराम से जाना 🚲
        कल मेरी छुट्टी है। कुछ हो तो फ़ोन करना।
        वह फ़ाइल मैंने साझा फ़ोल्डर में रख दी है।
        आज तो कमाल की बारिश हुई ☔
        आपके पास एक नया मैसेज है
        प्रोडक्ट टीम
        याशिका वर्मा
        करण मल्होत्रा
        दस मिनट में छोटी मीटिंग शुरू होगी ⏰
        डिज़ाइन अपडेट हो गया है, कल तक अपनी राय दे दें 🎨
        इस हफ़्ते के आँकड़े थोड़े बेहतर हैं, पर नमूना छोटा है। अभी कोई नतीजा न निकालें।
        कोई यह छोटा बदलाव देख सकता है? बस दो लाइनें हैं 🙋
        मैंने काम तीन हिस्सों में बाँटे हैं: ज़रूरी, हो सके तो, और नहीं करेंगे। तीसरा सबसे अहम है, क्योंकि लिख देने के बाद उस पर बार-बार बात नहीं करनी पड़ती।
        सुधार: रिलीज़ अब अगले मंगलवार 10:00 बजे है
        रिलीज़ अगले सोमवार 10:00 बजे है
        डिज़ाइन समीक्षा
        आदित्य राव
        तीसरे वर्शन में जगह बहुत बेहतर लग रही है ✨
        छोटी स्क्रीन पर अक्षर अब भी थोड़े भरे-भरे लगते हैं।
        गहरे मोड का कंट्रास्ट ठीक है?
        परिवार
        माँ
        पापा
        दीदी
        खाना तैयार है, घर आ जाओ 🍚
        रविवार को पार्क में टहलने चलें? 🌳
        फ़्रिज में फल रखे हैं, खा लेना 🍎
        आज सूर्यास्त कितना सुंदर है 🌇
        अगले बुधवार मैं देर से आऊँगा, आप लोग खा लेना।
        [फ़ोटो] समुद्र किनारे वीकेंड 🌊
        मकान मालिक
        इस महीने बिजली-पानी का बिल ₹1,240 है। महीने के अंत तक दे दें।
        कूड़ा गाड़ी अब शाम साढ़े सात बजे आएगी।
        ठीक है
        पुस्तक क्लब
        रोहन कपूर
        इस महीने की किताब उम्मीद से बेहतर निकली 📖
        तीसरे अध्याय से मैं सहमत नहीं हूँ। आप सब क्या सोचते हैं?
        कोई आते हुए कॉफ़ी ला सकता है? ☕
        पुराने सहपाठी
        क्लास मॉनिटर
        तारा जोशी
        मिलने की तारीख़ फ़िलहाल नवंबर में रखी है 🎓
        तस्वीरें स्कैन कर ली हैं, बाद में ग्रुप में भेजूँगी।
    """

    private const val ARABIC = """
        أنا
        حسنًا، سأرد عليك بعد قليل 👍
        وصلني. سأتأكد مرة أخرى لاحقًا.
        سأذهب لتناول الطعام ثم أنظر فيه 🍜
        انتهيت منه، ألقِ نظرة أخرى.
        ليلى حداد
        صباح الخير! تأجل اجتماع اليوم إلى الثالثة عصرًا ☕
        مررت الآن بالمكتبة الجديدة. هل نزورها في نهاية الأسبوع؟ 📚
        حدّثت التقويم، هل يظهر لديك؟
        ماذا تريد على العشاء؟ أي شيء يناسبني 🍲
        شكرًا لأنك قرأت المستند اليوم، ساعدتني كثيرًا 🙏
        هل تذكر الخطة التي تحدثنا عنها؟ أرى أن نجرب نسخة صغيرة أولًا بدل إنجاز كل شيء دفعة واحدة، فيسهل تغيير الاتجاه. ما رأيك؟
        وليد منصور
        هل انتهى دوامك؟ انتبه في الطريق 🚲
        غدًا إجازتي. إن احتجت شيئًا فاتصل بي.
        وضعت الملف في المجلد المشترك.
        يا له من مطر اليوم ☔
        لديك رسالة جديدة
        فريق المنتج
        ياسمين خوري
        كريم ناصر
        يبدأ الاجتماع القصير بعد عشر دقائق ⏰
        حُدّث التصميم، أرجو إرسال ملاحظاتكم قبل الغد 🎨
        أرقام هذا الأسبوع أفضل قليلًا، لكن العينة صغيرة. لنؤجل الاستنتاج.
        هل يراجع أحد هذا التعديل الصغير؟ سطران فقط 🙋
        قسمت القائمة إلى ثلاثة: ضروري، واختياري، وما لن نفعله. الثالث هو الأهم، فبعد كتابته لا نعود إلى مناقشته كل مرة.
        تصحيح: تأجل الإصدار إلى الثلاثاء 10:00
        الإصدار يوم الاثنين 10:00
        مراجعة التصميم
        سامي درويش
        المسافات في النسخة الثالثة مريحة أكثر ✨
        الخط على الشاشات الصغيرة ما زال ضيقًا.
        هل تباين الوضع الداكن مقبول؟
        العائلة
        أمي
        أبي
        أختي
        العشاء جاهز، تعال إلى البيت 🍚
        هل نتمشى في الحديقة يوم الأحد؟ 🌳
        ما زالت هناك فاكهة في الثلاجة 🍎
        ما أجمل غروب اليوم 🌇
        سأتأخر يوم الأربعاء القادم، تناولوا العشاء من دوني.
        [صورة] نهاية الأسبوع على البحر 🌊
        صاحب البيت
        فاتورة الماء والكهرباء هذا الشهر 240 ريالًا. أرجو الدفع قبل نهاية الشهر.
        صار موعد شاحنة النفايات السابعة والنصف مساءً.
        حسنًا
        نادي الكتاب
        طارق سلمان
        كتاب هذا الشهر أجمل مما توقعت 📖
        لا أتفق كثيرًا مع الفصل الثالث. ما رأيكم؟
        هل يحضر أحد القهوة في طريقه؟ ☕
        زملاء الدراسة
        عريف الصف
        هبة العلي
        لقاء الزملاء في نوفمبر مبدئيًا 🎓
        مسحت الصور ضوئيًا، سأرسلها إلى المجموعة لاحقًا.
    """

    val BY_LANGUAGE: Map<String, String> = mapOf(
        "en" to ENGLISH,
        "id" to INDONESIAN,
        "vi" to VIETNAMESE,
        "th" to THAI,
        "es" to SPANISH,
        "pt" to PORTUGUESE,
        "de" to GERMAN,
        "fr" to FRENCH,
        "ru" to RUSSIAN,
        "hi" to HINDI,
        "ar" to ARABIC,
    )
}
