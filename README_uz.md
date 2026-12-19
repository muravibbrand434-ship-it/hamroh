# Hamroh — telefonda ishlaydigan shaxsiy AI agent (Android)

Kompyuter kerak emas. Ilova telefonning o'zida ishlaydi: ochilishi bilan darrov tinglaydi, boshqa ilovalarga o'zi kiradi, bosadi, yozadi va ishni bajaradi.

## Nima qila oladi

- **Ovoz yoki matn bilan buyruq.** Masalan: «Telegramda Akmalga ertaga soat 10 da uchrashamiz deb yoz».
- **Istalgan ilovani ochish:** Telegram, Click, Payme, Yandex Go, Uzum va boshqalar nomi bo'yicha topiladi.
- **Ekranni ko'rish:** elementlar ro'yxatini o'qiydi, Android 11+ da ekran rasmini ham ko'radi.
- **Telefonda amal bajarish:** bosish, yozish, surish, orqaga qaytish, bildirishnomalarni ochish.
- **Telefonsiz ishlar:** savollarga javob beradi, tarjima qiladi, xat yozadi.
- **AI tanlash:** Claude, Gemini, ChatGPT yoki Zhipu ishlatiladi. Foydalanuvchi o'z kalitini qo'yadi.
- **Ustki oyna:** boshqa ilovada ishlayotganda tepada nima qilayotgani ko'rinib turadi va **«To'xtat»** tugmasi bor.
- **Xavfsizlik:** to'lov, xabar yuborish, o'chirish va buyurtma berishdan oldin «Ha / Yo'q» deb so'raydi. Parol va SMS kodni hech qachon o'zi kiritmaydi, ularni sizga topshiradi.
- **Asosiy yordamchi:** quvvat tugmasini bosib turganda darrov ochilib, tinglaydi.
- **Matn ulashish:** boshqa ilovadan matnni «Ulashish → Hamroh» qilsangiz, uni tarjima qiladi yoki javob yozadi.
- **Ovozli javob:** javoblarni ovoz chiqarib o'qib beradi.
- **Xotira:** suhbat davomida avvalgi gaplarni eslab turadi.

## APK'ni qanday olish (kompyutersiz ham bo'ladi)

**1-yo'l: GitHub orqali (bepul, avtomatik)**
1. github.com'da bepul hisob oching va yangi repozitoriy yarating.
2. Shu papkadagi hamma fayllarni yuklang ("Add file → Upload files").
3. "Actions" bo'limiga o'ting. "Hamroh APK" o'zi ishga tushadi va 5–10 daqiqa ichida tugaydi.
4. Tugagach, pastdagi **hamroh-apk** faylini yuklab oling. Ichida `app-debug.apk` bor.

**2-yo'l: Android Studio**
Papkani Android Studio'da oching va ▶ (Run) tugmasini bosing.

## Telefonga o'rnatish

1. APK'ni telefonga o'tkazib oching. "Noma'lum manbalardan o'rnatish"ga ruxsat bering.
2. Hamroh'ni oching, **Sozlamalar**da AI'ni tanlang va kalitni qo'ying.
3. **«Ruxsat berish»** tugmasini bosing: Maxsus imkoniyatlar → Hamroh → Yoqish.
   - Android 13+ da birinchi marta "Cheklangan sozlama" chiqsa: Sozlamalar → Ilovalar → Hamroh → ⋮ → "Cheklangan sozlamalarga ruxsat berish".
4. Tayyor. Buyruq bering.

## Telefonlar

- **Android 8 va undan yangi** (Samsung, Xiaomi, Redmi, Honor, Tecno va boshqalar): to'liq ishlaydi. Ekran rasmi Android 11+ da qo'shiladi.
- **iPhone**: Apple ilovalarga boshqa ilovalarni boshqarishni taqiqlaydi. iPhone uchun alohida, cheklangan versiya kerak (suhbat, tarjima, xat).

## Sotishdan oldin bilish kerak

- **Google Play** "Accessibility" ruxsatini ishlatadigan ilovalarni qattiq tekshiradi. Ilovaga tushuntirish va video kerak bo'ladi. Boshida APK'ni o'z saytingiz yoki Telegram orqali tarqatish osonroq.
- Hozir har bir foydalanuvchi o'z AI kalitini qo'yadi. Pullik "kalitsiz" tarif uchun keyin server kerak bo'ladi.
- Bu birinchi versiya (0.1). Haqiqiy telefonlarda sinab, xatolarni tuzatib borish kerak.

## Fayllar

- `MainActivity.kt` — suhbat oynasi, ovoz, asosiy yordamchi rejimi
- `Agent.kt` — agentning "miyasi": ekranga qaraydi, AI'dan so'raydi, bajaradi
- `HamrohService.kt` — telefonni boshqarish: o'qish, bosish, yozish, ilova ochish
- `Overlay.kt` — ustki oyna: holat, «To'xtat», «Ha / Yo'q»
- `LlmClient.kt` — Claude, Gemini, ChatGPT va Zhipu bilan aloqa
- `SettingsActivity.kt`, `Prefs.kt`, `Voice.kt` — sozlamalar va ovoz
