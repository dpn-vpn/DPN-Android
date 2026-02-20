# DPN-Android 🚀

Android Xray client with a modern UI, profile management, diagnostics, and secure config sharing.

Language docs:
- English: `README.md`
- فارسی: `docs/README.fa.md`
- 中文: `docs/README.zh.md`

<img width="576" height="1223" alt="image" src="https://github.com/user-attachments/assets/bc1b8f68-a096-4d94-863f-e63a79d7fe0d" />



## Features ✨
- Xray core integration (`libv2ray.aar`)
- Fast profile ping scan with accurate re-check
- Auto-connect to best profile (lowest ping)
- Profile groups and sorting
- Optional caption for profiles (shown under ping in list)
- QR/P2P sharing
- Secure `.dpnv` import/export via `dpns`
- IPv6 toggle, MTU/DNS settings
- Resource manager for geo files
- Android TV support
- EN/FA/ZH UI localization

## Build 📦
1. Put `libv2ray.aar` in `app/libs/` (required).
2. Optional: put `libv2ray-sources.jar` in `app/libs/`.
3. Create `secrets.properties` in repo root:

```properties
UPDATE_URL=
DPNS_PATTERN=replace_with_private_secret_pattern
```

4. Build debug:

```bash
./gradlew :app:assembleDebug
```

APK output:
- `app/build/outputs/apk/debug/`

## Security 🔐
- `DPNS_PATTERN` is externalized in `secrets.properties` and ignored by git.
- Do not commit private keys, tokens, or `secrets.properties`.

## Third-party attribution 📚
See `NOTICE.md` for dependency attribution and upstream sources.

## License ⚖️
This repository includes a `LICENSE` file. Keep `LICENSE` and `NOTICE.md` in forks/releases.
