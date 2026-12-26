# Car head unit handoff

Made by Car Check 2.0 at 2022-01-02 15:37:55 (unit clock). Every value was read from the unit. Identifiers are **not hidden**.

## Device

| Item | Value |
|---|---|
| Firmware build | K2001N_NWD_S212909.20230714.142714 |
| Fingerprint | Allwinner/t3_k2001_nwd/t3-k2001-nwd:7.1.1/NMF27D/20230705:user/test-keys |
| Android | Settings show 7.1.1; API 25; framework classes match 7.0 or 7.1 |
| Security patch | 2017-03-05 |
| Kernel | 3.10.65 |
| Chip and board | t3, sun8iw11p1, exdroid, t3-k2001-nwd |
| ABIs | armeabi-v7a,armeabi |
| MCU version | V3.7-FF01-20221119-A02-CAN0000-00-00-DVD00000000-00 |
| Screen | 1024 x 600, 160 dpi |
| Input devices | sunxi-ths, car_reverse.19, ipod_detect, arm_mute_fun, sunxi-keyboard, sunxi_ir_recv, axp22-powerkey, nwd_ad_key, gt9xx_ts |
| OpenGL ES | declared 2.0; driver OpenGL ES 2.0 |
| GPU | ARM Mali-400 MP |
| RAM | 2.0 GB total, 1.0 GB free, app heap limit 192 MB |
| Storage | 19.8 GB free of 25.1 GB |
| USB1 path | /mnt/media_rw/udisk (mounted) |
| USB2 path | /mnt/media_rw/udiskh (not mounted) |
| USB3 path | /mnt/media_rw/udisk3 (not mounted) |

## Blockers

- Real API level is 25. Apps with a higher minSdk cannot be installed, whatever version Settings shows.
- 32-bit only. APKs with native code must include armeabi-v7a.
- The graphics driver reports OpenGL ES 2.x only. Apps that need ES 3.0 will not work.
- System WebView is version 52. Modern web pages inside apps can fail.
- Treble is not reported, so generic Android system images are not an upgrade route.
- No su file was found, so apps cannot back up or change system partitions.
- The unit's clock says 2022. Secure connections and file dates can be wrong.
- Android reports the paired OBDII adapter as DEVICE_TYPE_LE. Classic SPP still connected, so apps must not use device.type to choose the connection.

## OBDII test

Classic SPP connected: yes. Car answered: yes.

Everything works over Bluetooth Classic (SPP): adapter and car. An app that still cannot connect has a fault of its own, or another app is holding the adapter.

## Key packages

| Package | Version | Code | minSdk | targetSdk | State |
|---|---|---|---|---|---|
| com.android.webview | 52.0.2743.100 | 275610000 | 21 | 25 | Built into firmware |
| com.android.chrome | 119.0.6045.193 | 604519320 | 24 | 34 | Installed or updated in /data |
| com.google.android.gms | 26.17.32 (040300-907773076) | 261732000 | 23 | 37 | Installed or updated in /data |
| com.google.android.gsf | 7.0-3037786 | 24 | 24 | 24 | Built into firmware |
| com.android.vending | 51.5.21-24 [0] [PR] 916190111 | 85152100 | 24 | 37 | Installed or updated in /data |
| com.android.bluetooth | 7.1.1 | 25 | 25 | 25 | Built into firmware |
| com.bt.bc03 | 2.1.6 | 216 | 17 | 17 | Built into firmware |
| com.aistudio.apexobd.kxrmvq | 1.0 | 1 | 24 | 37 | Installed or updated in /data |

## OTA signing keys

```
testkey.x509.pem sha256 a40da80a59d170caa950cf15c18c454d47a39b26989d8b640ecd745ba71bf5dc
```

## Not readable

Nothing in the device table was unreadable.

## Files in this folder

- `carcheck-bundle.json`: all data, structured
- `CarCheck-2.0-raw.txt`: complete raw dump
- `CarCheck-2.0-obd-probe.txt`: OBDII commands, replies and exceptions

## Limits

- Do not flash, root or reset the unit based on this file.
- Firmware must match the build, screen and touch controller above.
