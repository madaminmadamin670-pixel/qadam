# Play Market'ga chiqarish

Tartib bo'yicha boring. Inglizcha matnlarni o'zgartirmasdan nusxalasangiz bo'ladi, ularni Google tekshiruvchilari o'qiydi.

## 0. Oldindan kerak

- [Play Console](https://play.google.com/console/signup) akkaunti: bir martalik [25 dollar](https://support.google.com/googleplay/android-developer/answer/6112435), pasport va to'lov kartasi (prepaid karta o'tmaydi). Akkaunt 18 yoshdan ochiladi. Pasport va karta bir xil ismda bo'lsin: ma'lumot noto'g'ri chiqsa, 25 dollar qaytarilmaydi.
- `gradle.properties` da `qadam.support.email`. Bu manzil ilovada va veb-sahifada hammaga ko'rinadi, shuning uchun alohida pochta oching.
- Firebase ([README](../README.md#firebase-ulash)). Ulamasangiz ham chiqarsa bo'ladi, lekin unda hisoblar faqat telefonda saqlanadi. Keyin yangi versiya bilan ulash ham mumkin.

## 1. Ikki veb-sahifa

Play maxfiylik siyosati va [hisobni o'chirish sahifasi](https://support.google.com/googleplay/android-developer/answer/13327111) manzilini so'raydi. Ikkalasi ham tayyor:

```bash
node play/site/build.mjs
```

```bash
npx vercel deploy --prod play/site/dist
```

Netlify'da `play/site/dist` papkasini brauzerga tashlasangiz bo'ldi. Kerakli manzillar:

- Maxfiylik siyosati: `https://SAYT/`
- Hisobni o'chirish: `https://SAYT/delete.html`

Google login yoqilgan bo'lsa, Google Cloud → Credentials → *Web client* → *Authorized JavaScript origins* ga sayt manzilini qo'shing.

## 2. Ilova yaratish

**Create app**: nomi `Qadam`, asosiy til **Russian (ru-RU)**, App, Free. O'zbek tili Play sahifasi tillari orasida yo'qqa o'xshaydi, shuning uchun matnlar rus va ingliz tilida, oxirida o'zbekcha satr bor. Ro'yxatda o'zbekchani ko'rsangiz, uni ham qo'shing.

## 3. App content

| Bo'lim | Javob |
|---|---|
| Privacy policy | `https://SAYT/` |
| App access | *All functionality is available without special access* (mehmon rejimi bor) |
| Ads | No |
| Content rating | Kategoriya: *All other app types*. Hamma savolga No |
| Target audience | 13–15, 16–17, 18+. 13 yoshgacha belgilamang, aks holda bolalar siyosati qo'shiladi |
| Data safety | Pastdagi jadval |
| Government apps, Financial features | Yo'q |
| Health apps | *Health and fitness → Activity and fitness* ([talab](https://support.google.com/googleplay/android-developer/answer/14738291)) |
| Advertising ID | No |
| Foreground service permissions | Pastdagi matn va video |

### Data safety

**Firebase ulanmagan bo'lsa:** "Does your app collect or share any of the required user data types?" → **No**. Ma'lumot telefondan chiqmaydi.

**Firebase ulangan bo'lsa:** → **Yes**, encrypted in transit: **Yes**, account creation: *Username and password* (Google login yoqilsa, *OAuth* ham), delete account URL: `https://SAYT/delete.html`.

| Data type | Collected | Shared | Ixtiyoriymi | Purpose |
|---|---|---|---|---|
| Personal info → Name | ha | yo'q | ha | App functionality, Account management |
| Personal info → Email address | ha | yo'q | ha | Account management |
| Personal info → User IDs | ha | yo'q | ha | Account management |
| Health and fitness → Health info (bo'y, vazn) | ha | yo'q | ha | App functionality |
| Health and fitness → Fitness info (qadam, yurish) | ha | yo'q | ha | App functionality |

"Ixtiyoriy", chunki mehmon rejimida hech narsa yuborilmaydi. `qadam.guests=false` qilsangiz, hammasini *required* deb belgilang.

### Foreground service

Turi: **Health**. [Talab](https://support.google.com/googleplay/android-developer/answer/13392821): nima uchun kerakligi va ishlashi ko'ringan video havolasi.

> Qadam is a step counter. The foreground service listens to the phone's step counter sensor so that steps are recorded all day, including while the app is closed. The user starts it by tapping "Allow" on the permission page, sees the steps of the day in the ongoing notification, and can stop it at any time in Profile → Count steps. If the service were deferred or interrupted, steps would be attributed to the wrong hour or lost, and the current step count in the notification and the home screen widget would be wrong.

**Video (30–40 soniya, telefonning ekran yozuvi, YouTube'ga *Unlisted* qilib yuklang):**

1. Ilovani oching, ruxsat sahifasida "Ruxsat berish" ni bosing.
2. Bildirishnomalar pardasini tushiring: qadam soni turgan bildirishnoma ko'rinsin.
3. Ilovani yoping, 20–30 qadam yuring.
4. Pardani yana tushiring: son oshgani ko'rinsin.
5. Profil → "Qadamlarni sanash" ni o'chiring: bildirishnoma yo'qolsin.

## 4. Store listing

Matnlar `play/listing/ru-RU` va `en-US` da, rasmlar `play/graphics` da.

| Maydon | Fayl |
|---|---|
| App name, Short, Full description | `title.txt`, `short_description.txt`, `full_description.txt` |
| App icon | `icon-512.png` |
| Feature graphic | `feature-ru.png`, `feature-en.png` |
| Phone screenshots | `ru/phone-1…5.png`, `en/phone-1…5.png`, tartibini buzmang: orqadagi aylana rasmdan rasmga to'lib boradi |
| 7-inch va 10-inch tablet | `ru/tablet-1…3.png`, `en/tablet-1…3.png` |
| Category | Health & Fitness |

## 5. Closed test

13-noyabr 2023 dan keyin ochilgan **shaxsiy** akkauntda production'dan oldin [12 tester 14 kun ketma-ket](https://support.google.com/googleplay/android-developer/answer/14151465) yopiq testda turishi shart. Console telefoningizni ham Play Console mobil ilovasi orqali tasdiqlashni so'raydi.

1. **Testing → Closed testing → Create track**. Birinchi yuklashda **Play App Signing** ni qabul qiling. Shundan keyin Play'dagi ilova Google kaliti bilan imzolanadi, shuning uchun telefonga APK orqali o'rnatilgan nusxani o'chirib, Play'dan qayta o'rnatish kerak. Firebase ulangan va hisobga kirilgan bo'lsa, qadamlar qaytadi.
2. `app/build/outputs/bundle/release/app-release.aab` ni yuklang, *Release notes* ga `release_notes.txt` ni qo'ying.
3. **Testers**: Google Group oching, guruh manzilini qo'shing, *opt-in* havolasini tarqating. Zaxira bilan 15–20 odam yig'ing: 12 tadan kamayib ketsa, hisob buziladi.
4. Testerlar havolani ochib **Become a tester** ni bosishi va ilovani Play'dan o'rnatishi kerak.
5. 14 kundan keyin **Dashboard → Apply for production**. Javob odatda 7 kungacha keladi. Savollarda testerlar nima degani va siz nimani tuzatganingiz so'raladi, shuning uchun fikrlarni yozib boring.

Play'dan o'rnatilgan ilovada Google login ishlashi uchun **App signing** sahifasidagi SHA-1 ni Firebase'ga qo'shishni unutmang.

## 6. Chiqarishdan oldingi tekshiruv

- [ ] Haqiqiy telefonda 1 kun yurib ko'rdim, telefonni o'chirib yoqdim, qadam yo'qolmadi
- [ ] Hisob ochish, chiqish, qayta kirish, boshqa telefonda tiklash
- [ ] Hisobni ilovada va veb-sahifada o'chirish
- [ ] Vidjet, kechki eslatma
- [ ] Xiaomi, Samsung yoki Honor'da: Profil → "Fonda ishlashiga ruxsat"
