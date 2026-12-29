# Qadam 2.1

Kechagi o'zingiz bilan poyga qiladigan qadam sanagich, Android va iPhone uchun bitta kod bazasida: Kotlin Multiplatform va Compose Multiplatform. Android 8+ (targetSdk 36), iOS 16+.

- **Play Market'ga chiqarish:** [play/README.md](play/README.md)
- **iPhone:** pastdagi "iPhone" bo'limi, Mac shart emas
- **Login va cloud:** pastdagi "Firebase ulash" bo'limi

## Nima bor

| Bo'lim | Tarkibi |
|---|---|
| Bugun | Aylana progress: bugun, kecha shu payt, odatdagi kun. Masofa, kkal, faol vaqt, soatma-soat grafik, streak |
| Statistika | Hafta, oy, yil. Oldingi davr bilan taqqoslash, yurishlar ro'yxati |
| Yutuqlar | 24 ta koshin |
| Yurish | Sekundomer, temp, qadam/daqiqa, pauza |
| Profil | Email, parol yoki Google bilan kirish, mehmon rejimi, hisobni o'chirish, CSV eksport |
| Tizim | Vidjet, 2 xil eslatma, tungi rejim, km/mil, launcher shortcut |
| Tillar | O'zbekcha (lotin, kirill), ruscha, inglizcha. Ilova ichida almashtiriladi |

## Ishga tushirish

Android Studio'ning oxirgi stable versiyasida papkani oching va Run bosing. Terminaldan JDK 21 va Android SDK kerak (`ANDROID_HOME` yoki `local.properties` da `sdk.dir`):

Linux:

```bash
./gradlew :app:installDebug
```

Windows:

```bash
.\gradlew.bat :app:installDebug
```

## iPhone

Kodni Windows va Linux'da yozib, tekshirsa bo'ladi, lekin iPhone ilovasini faqat Mac yig'adi. Mac bo'lmasa, buni GitHub Actions qiladi:

1. Loyihani GitHub'ga yuklang (private repo ham bo'ladi).
2. **Actions → iPhone → Run workflow**. `main` ga push qilinganda ham o'zi ishga tushadi.
3. Tugagach, `natija` branch'idan `Qadam.ipa` ni oling. Alohida **Simulyator** workflow'i ilovani simulyatorda ochadi va har sahifaning suratini `rasmlar` branch'iga qo'yadi. Xato bo'lsa, sababi o'sha branch'ning `logs/` papkasida.

GitHub'da Mac'lar navbati uzoq bo'lsa, workflow'dagi `runs-on` ni almashtirib ko'ring: `.ipa` ga istalgan Mac to'g'ri keladi, simulyatorga esa Apple silicon kerak.

Private repo'da Mac daqiqalari GitHub'ning bepul limitini taxminan 10 barobar tez sarflaydi (oyiga ~200 daqiqa), public repo'da bepul.

Mac bor bo'lsa, `iosApp/Qadam.xcodeproj` ni Xcode 26'da ochib Run bosing (JDK 21 va Android SDK kerak). Haqiqiy telefon uchun `iosApp/Config.xcconfig` ga `TEAM_ID` yoziladi.

### Telefonga o'rnatish (bepul, sinash uchun)

1. Windows'ga Apple saytidagi iTunes va iCloud'ni o'rnating (Microsoft Store'dagisi to'g'ri kelmaydi, bo'lsa avval o'chiring), keyin [Sideloadly](https://sideloadly.io) ni. iPhone'ni kabel bilan ulab, **Trust** ni bosing.
2. `Qadam.ipa` ni tortib tashlang, Apple ID bilan kiring. Buning uchun **alohida Apple ID** oching: asosiy parolingizni begona dasturga bermang.
3. iPhone'da **Settings → Privacy & Security → Developer Mode** ni yoqing, **Settings → General → VPN & Device Management** da sertifikatga ishonch bildiring.

Bepul Apple ID bilan o'rnatilgan ilova 7 kun ishlaydi, keyin qayta o'rnatiladi (tarix saqlanib qoladi).

### TestFlight va App Store

Apple Developer hisobi kerak (yiliga 99 $). App Store Connect'da ilovani oching, `.github/workflows/testflight.yml` boshida yozilgan 4 ta secret'ni GitHub'ga qo'shing va **Actions → TestFlight → Run workflow** ni bosing. Mac bu yerda ham kerak emas. Ilova chiqqach, uning raqamini `qadam.appstore.id` ga yozing: ulashilgan rasm yonida havola paydo bo'ladi.

### Android'dan farqi

| | Android | iPhone |
|---|---|---|
| Qadamni kim sanaydi | Ilovaning o'zi, orqa fonda | iPhone'ning harakat chipi. Ilova uning 7 kunlik xotirasini o'qiydi, shuning uchun birinchi ochilishdayoq o'tgan hafta ko'rinadi |
| Doimiy bildirishnoma | Bor | Yo'q, iOS'da bunday narsa kerak emas |
| Maqsad va yutuq xabari | Darhol | Ilova ochilganda yoki iOS uni orqa fonda uyg'otganda |
| "Turib yuring" eslatmasi | Bor | Yo'q: iOS ilovani aniq vaqtda uyg'otmaydi |
| Google bilan kirish | Bor | Yo'q. App Store qoidasiga ko'ra yoniga Sign in with Apple ham qo'yilishi kerak bo'lardi |
| Vidjet | Bosh ekran | Bosh ekran va qulf ekrani, taxminan har 20–60 daqiqada yangilanadi |

## Firebase ulash

`gradle.properties` dagi Firebase qiymatlari bo'sh tursa, hisoblar faqat telefonning o'zida saqlanadi va ilova buni foydalanuvchiga aytib turadi. Cloud uchun:

1. [console.firebase.google.com](https://console.firebase.google.com) da loyiha oching. Analytics kerak emas.
2. **Authentication → Sign-in method**: *Email/Password* ni yoqing.
3. **Firestore Database → Create database**: *Standard edition*, *production mode*, joylashuv `eur3`. Joylashuvni keyin o'zgartirib bo'lmaydi.
4. Xavfsizlik qoidalarini yuboring:

   ```bash
   cd firebase
   ```

   ```bash
   npx firebase-tools login
   ```

   ```bash
   npx firebase-tools deploy --only firestore:rules --project LOYIHA_ID
   ```

5. **Project settings → General** dan ikki qiymatni `gradle.properties` ga ko'chiring:

   ```properties
   qadam.firebase.projectId=LOYIHA_ID
   qadam.firebase.apiKey=WEB_API_KEY
   ```

`google-services.json` kerak emas: ilova Firebase bilan REST orqali gaplashadi, shuning uchun APK ham kichik.

### Google bilan kirish (ixtiyoriy)

1. **Project settings → Your apps → Add app → Android**: package `uz.qadam.app`.
2. Shu yerga 3 ta SHA-1 qo'shing: debug kalit, upload kalit va Play App Signing kaliti. Oxirgisi Play Console'ning **App signing** sahifasida chiqadi, u qo'shilmasa Play'dan o'rnatilgan ilovada Google tugmasi ishlamaydi.

   ```bash
   ./gradlew :app:signingReport
   ```

3. **Authentication → Sign-in method → Google** ni yoqing va *Web client ID* ni ko'chiring:

   ```properties
   qadam.google.webClientId=XXXX.apps.googleusercontent.com
   ```

### API kalitni himoyalash

Firebase API kaliti parol emas, u faqat "bu so'rov qaysi loyihaga" degan belgi. Ma'lumotni `firestore.rules` himoya qiladi: har kim faqat o'zinikini o'qiydi va yozadi. Lekin birov kalitni APK ichidan olib, sizning kvotangizni sarflashi mumkin. Buning oldini olish uchun [Google Cloud → Credentials](https://console.cloud.google.com/apis/credentials) da:

| Kalit | Application restrictions | API restrictions |
|---|---|---|
| Android uchun (`apiKey`) | Android apps: `uz.qadam.app` + o'sha 3 ta SHA-1 | Identity Toolkit API, Token Service API, Cloud Firestore API |
| iPhone uchun (`iosApiKey`), yangi kalit oching | iOS apps: `uz.qadam.app` | Xuddi shu 3 ta |
| Veb-sahifa uchun (`webApiKey`), yangi kalit oching | Websites: sahifangiz manzili | Xuddi shu 3 ta |

### Narxi

Bepul Spark tarifida Firestore kuniga 20 000 yozish va 50 000 o'qish beradi ([narxlar](https://firebase.google.com/pricing)). Ilova har sinxronlashda odatda 1–2 ta document yozadi, ya'ni bir odam kuniga 10 marta ochsa, bu taxminan 1 000–2 000 kunlik foydalanuvchiga yetadi.

## Sozlamalar

Hammasi `gradle.properties` da:

| Kalit | Vazifasi |
|---|---|
| `qadam.firebase.apiKey`, `qadam.firebase.projectId` | Login va sinxronlash |
| `qadam.firebase.iosApiKey` | iPhone uchun alohida kalit. Bo'sh bo'lsa, `apiKey` ishlatiladi |
| `qadam.firebase.webApiKey` | Hisobni o'chirish veb-sahifasi uchun alohida kalit |
| `qadam.google.webClientId` | Bo'sh bo'lsa, Google tugmasi ko'rinmaydi |
| `qadam.support.email` | "Bizga yozish" va maxfiylik siyosatidagi manzil. Play uchun majburiy |
| `qadam.appstore.id` | App Store'dagi ilova raqami. Bo'sh bo'lsa, iPhone'dan havola ulashilmaydi |
| `qadam.guests` | `false` bo'lsa, ilova hisobsiz ishlamaydi |

## Release

Imzo kaliti `qadam-upload.jks`, parollari `keystore.properties` da. Ikkalasi ham `.gitignore` da: GitHub'ga chiqarmang, zaxira nusxasini alohida saqlang.

Har yangi versiyada `app/build.gradle.kts` dagi `versionCode` ni oshiring (iPhone'niki `iosApp/Config.xcconfig` da), keyin:

Linux:

```bash
./gradlew :app:bundleRelease :app:assembleRelease
```

Windows:

```bash
.\gradlew.bat :app:bundleRelease :app:assembleRelease
```

- Play uchun: `app/build/outputs/bundle/release/app-release.aab`
- Telefonga: `app/build/outputs/apk/release/app-release.apk`

## Testlar

```bash
./gradlew :core:jvmTest :shared:jvmTest :app:testDebugUnitTest
```

Emulator yoki telefon kerak emas: Android ekranlari Robolectric'da chiziladi, rasmlari `app/build/screens` ga tushadi, iPhone o'lchamidagilari esa `shared/build/pictures` ga. `LayoutTest` va `EntryLayoutTest` har ekranni 9 xil telefonda (kichik, planshet, yotiq, 200% shrift, 4 til) tekshiradi: birorta yozuv kesilsa, test yiqiladi.

Cloud testlari Firebase emulatorlarini talab qiladi, ularsiz o'tkazib yuboriladi (skipped). Java 21 va Node kerak. `firebase` papkasida:

Linux:

```bash
npx firebase-tools emulators:exec --project demo-qadam "cd .. && ./gradlew :core:jvmTest :app:testDebugUnitTest"
```

Windows:

```bash
npx firebase-tools emulators:exec --project demo-qadam "cd .. && .\gradlew.bat :core:jvmTest :app:testDebugUnitTest"
```

## Tuzilishi

```
core/      hisob-kitob: streak, poyga, yutuqlar, login, sinxronlash. Telefonga bog'liq joyi yo'q
shared/    ilovaning o'zi, ikkala telefon uchun bitta
  commonMain/  data/ (Room, sozlamalar), steps/, account/, lang/, ui/ (hamma ekranlar), art/ (halqa, ulashiladigan rasm)
  iosMain/     iPhone'ning o'z ishlari: qadam xotirasi, eslatmalar, Keychain, vidjetga ma'lumot
app/       Android'ning o'z ishlari: sensor, foreground service, eslatmalar, vidjet, Google login, WorkManager
  src/main/res/  matnlar, ranglar, ikonkalar, shriftlar. iPhone ham shularni oladi
iosApp/    Xcode loyihasi: ilova qobig'i (Swift) va vidjet (SwiftUI)
buildSrc/  Android resurslarini iPhone ham o'qiydigan Kotlin kodiga aylantiradi
firebase/  Firestore qoidalari va emulator sozlamasi
play/      Play Market: matnlar, rasmlar, veb-sahifalar, qo'llanma
```

Qadam qanday sanaladi: `StepService` telefonning `TYPE_STEP_COUNTER` sensorini tinglaydi, `core/Steps.kt` esa sensorning umumiy sonidan kunlik va soatlik qadamni chiqaradi. Telefon o'chib yonsa yoki sensor nolga qaytsa, hisob buzilmaydi. Bunday sensor bo'lmasa, `StepDetector` akselerometrdan sanaydi. iPhone'da `Recall.kt` harakat chipining xotirasini soatma-soat o'qib, kitobga faqat yangi qadamlarni yozadi.
