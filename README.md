# Stock Radar Android Widget — โปรเจกต์พร้อมเปิดรันทันที

โปรเจกต์ Android Studio ครบชุด (ไม่ต้องก๊อปไฟล์ไปวางเอง) มีให้เลือกติดตั้ง 2 วิธี:

## วิธีที่ 1: เปิดใน Android Studio แล้วกด Run
1. แตกไฟล์ `StockRadarWidget-FullProject.zip`
2. เปิด Android Studio → **File → Open** → เลือกโฟลเดอร์ `StockRadarWidget-FullProject`
3. รอ Gradle Sync เสร็จแล้วกด **Run** ลงมือถือ Android
4. เปิดแอปบนมือถือแล้วกดปุ่ม **"วาง Widget บนหน้าจอโฮม"**

## วิธีที่ 2: ให้ GitHub Actions บิลด์ไฟล์ `.apk` อัตโนมัติ (ไม่ต้องลง Android Studio)
1. สร้าง Repository ใหม่บน GitHub แล้วอัปโหลดไฟล์ในโฟลเดอร์นี้ขึ้นไป
2. ไปที่แท็บ **Actions** → Workflow **Build Android APK** จะรันอัตโนมัติ
3. เมื่อขึ้นสีเขียว ดาวน์โหลดไฟล์ **StockRadarWidget-debug-apk** (`app-debug.apk`) มาติดตั้งลงมือถือ Android ได้เลย
