# DPN-Android 🚀

کلاینت اندرویدی Xray با رابط کاربری مدرن، مدیریت پروفایل، ابزار تشخیص و اشتراک امن کانفیگ.

## قابلیت ها ✨
- اتصال به هسته Xray با `libv2ray.aar`
- پینگ گیری سریع با بازبینی دقیق
- اتصال خودکار به بهترین پروفایل (کمترین پینگ)
- گروه بندی و مرتب سازی پروفایل ها
- کپشن اختیاری برای پروفایل ها (نمایش زیر پینگ)
- اشتراک گذاری QR/P2P
- ایمپورت/اکسپورت امن `.dpnv` با `dpns`
- تنظیمات IPv6 و MTU و DNS
- مدیریت فایل های geo
- پشتیبانی Android TV
- رابط کاربری سه زبانه EN/FA/ZH

## بیلد 📦
1. فایل `libv2ray.aar` را داخل `app/libs/` قرار بده.
2. در صورت نیاز `libv2ray-sources.jar` را هم اضافه کن.
3. فایل `secrets.properties` را در ریشه پروژه بساز:

```properties
UPDATE_URL=
DPNS_PATTERN=private_secret_pattern
```

4. بیلد دیباگ:

```bash
./gradlew :app:assembleDebug
```

خروجی:
- `app/build/outputs/apk/debug/`

## امنیت 🔐
- مقدار `DPNS_PATTERN` از سورس جدا شده و داخل git قرار نمی گیرد.
- توکن ها و کلیدها و `secrets.properties` را پابلیک نکن.

## منبع هسته ها 📚
جزئیات attribution در `NOTICE.md` ثبت شده است.
