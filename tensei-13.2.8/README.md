# TenSeiGram v13.2.8 - source delta

This folder contains the complete source delta for TenSeiGram v13.2.8 over
upstream Telegram 13.4.3 (commit ac44f6f2).

- `tensei-13.2.8.patch` - the full patch (182 diff entries covering 179 unique files).
- `files/` - the 179 changed files at their real relative paths, in their final v13.2.8 state.

Applying the patch to a pristine upstream Telegram 13.4.3 checkout - or copying
`files/` over it - reproduces the exact source tree that produced the shipped
TenSeiGram v13.2.8 APK (package com.tensei.mod, versionCode 72985, signer
SHA-256 72f0a3801fb58f944166305a04f6490cae305b810742b4b6f1c89d5965dd1565).
