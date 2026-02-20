# DPNS Core

This module contains the DPN secure container logic (`.dpnv`).

- Input: raw profile name + config content + user passphrase.
- Output: encrypted `DPNV1` envelope (AES-256-GCM + PBKDF2-HMAC-SHA512).
- Goal: reuse the same JVM core on Android and Windows builds.

If you want this part to remain closed-source later, keep app integration public and replace this module with a private binary artifact.
