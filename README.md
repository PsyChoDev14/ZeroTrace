<div align="center">

# ZeroTrace VPN

**A fast, simple Xray VPN client for Android, built for Sri Lankan networks.**

[![Latest release](https://img.shields.io/github/v/release/PsyChoDev14/ZeroTrace?color=5468FF&label=release&style=flat-square)](https://github.com/PsyChoDev14/ZeroTrace/releases/latest)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#install)
[![Engine: Xray-core](https://img.shields.io/badge/engine-Xray--core-7C4DFF?style=flat-square)](https://github.com/XTLS/Xray-core)
[![License: MIT](https://img.shields.io/badge/license-MIT-FFA502?style=flat-square)](LICENSE)

[**Download**](https://github.com/PsyChoDev14/ZeroTrace/releases/latest) · [Features](#features) · [Install](#install) · [Privacy](#privacy) · [Build](#build-from-source)

</div>

---

## Features

**Works with any provider.** Paste a `vless://`, `vmess://`, `trojan://` or `ss://` link, scan a QR code, paste a full Xray JSON config, or paste a provider's **subscription link** to add every server at once.

**NetchSuite account (optional).** Sign in with Google to sync your plans as servers automatically, see your balance, and track each plan's data usage. Everything else works without an account.

**Tells you when something is wrong.** After connecting, ZeroTrace checks that real traffic gets through. If your plan has expired or the server is down, you see a clear warning instead of a false "Connected". It also warns you when a plan is about to expire or is nearly out of data.

**Built for local networks.** TLS fragmentation (DPI bypass) for restricted carriers, an editable SNI / bug host per server, and per-app split tunneling, so banking and local apps can skip the VPN.

**Light on your battery.** No background polling every second, no animations while you are connected, and minimal logging.

**Everyday conveniences.** Quick Settings tile and home-screen widget for one-tap connect, ad-blocking DNS (AdGuard, Cloudflare, Quad9), server ping tests, and in-app updates.

| Protocol | Transports |
| :-- | :-- |
| VLESS | Reality, Vision, TLS, WebSocket, gRPC, HTTPUpgrade, TCP |
| VMess | TLS, WebSocket, gRPC, TCP |
| Trojan | TLS, WebSocket, gRPC, TCP |
| Shadowsocks | AEAD ciphers (aes-128-gcm, aes-256-gcm, chacha20-poly1305) |

---

## Install

1. Open the [latest release](https://github.com/PsyChoDev14/ZeroTrace/releases/latest).
2. Download the APK that matches your phone:

   | File | For |
   | :-- | :-- |
   | `ZeroTrace-vX.Y.Z-arm64.apk` | Most phones from the last few years |
   | `ZeroTrace-vX.Y.Z-armeabi-v7a.apk` | Older or budget phones running 32-bit Android (for example Galaxy A02 / M02) |

   If the 64-bit APK says **"App not installed"**, use the 32-bit one.
3. Open the file and tap **Install**. Allow installs from your browser or file manager if Android asks.

After the first install, ZeroTrace updates itself in the app and picks the right APK for your phone automatically.

## Using it

1. Tap **+** and paste a link, scan a QR code, or paste a subscription link. Or sign in with your NetchSuite account.
2. Tap the big **Connect** button. Android asks once for VPN permission.
3. If something does not work, go to **Settings → Diagnostics** and send the report to support. It includes the server, the connection check result and recent errors, but never your password or UUID.

---

## Privacy

ZeroTrace does not log the websites you visit or your DNS queries.

The app sends **anonymous usage analytics** to help keep the service running. Here is exactly what is sent:

- **On app open:** a random install ID, the app version, phone model and Android version.
- **On connect:** the above, plus the protocol, the server name and address you connected to.
- **About every 5 minutes while connected:** the above, plus connection time, current speed and the names of apps that used the VPN in that session.

Account tokens are stored with Android's encrypted storage. Server configs are stored in the app's private storage. If you sign in, your plans are fetched from `dash.novalink.lk`.

---

## Build from source

Requirements: JDK 21 and the Android SDK (platform 34).

```bash
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug       # debug APKs in app/build/outputs/apk/debug/
```

Releases are published with `./release.sh`. It bumps the version, builds the 64-bit and 32-bit APKs, tags the release, uploads the APKs to GitHub and updates `version.json`, the in-app update feed.

<details>
<summary>How it works</summary>

```
Jetpack Compose UI
        │
Android VpnService (TUN interface, split tunneling)
        │
hev-socks5-tunnel  ──►  Xray-core (via libXray)  ──►  your server
```

| Folder | What is in it |
| :-- | :-- |
| `app/src/main/java/lk/novalink/zerotrace/core/` | Xray engine control, config generator, connection check, updater, analytics |
| `.../parser/` | Link parsers for VLESS, VMess, Trojan, Shadowsocks |
| `.../service/` | VPN service and Quick Settings tile |
| `.../data/` | Saved servers, settings, traffic stats, NetchSuite account |
| `.../ui/` | Screens and components (Jetpack Compose) |
| `scripts/publish_update.py` | Release automation |
| `version.json` | In-app update feed |

</details>

---

<div align="center">
<sub>Made by <b>Nadun Gawesh</b> · <a href="https://nexauracore.com">Nexaura Core</a> · NovaLink LK</sub>
</div>
