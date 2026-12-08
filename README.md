# Motorola NFC UID Emulator / Motorola NFC UID 模擬工具

Experimental Android card manager using a Motorola OEM NFC interface. **UID emulation is implemented; full MIFARE Classic emulation is not.**

使用 Motorola OEM NFC 介面的實驗性 Android 卡片管理工具。**目前支援 UID 模擬，尚未支援完整 MIFARE Classic 模擬。**

[English](#english) · [繁體中文](#繁體中文) · [Research / 研究紀錄](docs/RESEARCH.md)

**[Download APK v1.0 / 下載 1.0 安裝檔](https://github.com/SQR11211/motorola-nfc-uid-emulator/releases/tag/v1.0)**

## English

### Features

- Import card JSON and preserve the original file byte for byte, including block data and extra metadata.
- Record a UID manually or scan an NFC-A card for UID metadata. Scanning does not read Classic sectors.
- Select a saved profile and apply its UID through the phone's OEM NFC interface.
- Restore normal NFC when you stop or leave the screen; resume an enabled profile when you return.
- Store profiles in private app storage, with no Internet permission and Android backup disabled.

**Saving a complete dump does not program its sectors or keys into the NFC controller.** Emulation applies only the UID, using the tested phone's NFC-A/ISO-DEP parameters, including SAK `0x20`. Readers requiring Classic SAK `0x08`, Crypto1 authentication or sector contents are unsupported.

### Compatibility and evidence

Tested on **Motorola edge 70, Android 17, ST54L**, with stock firmware, a locked bootloader and no root. This is device/firmware specific, not a general Android HCE implementation. Other devices may lack the OEM method or reject access even after granting permission.

Controller readback confirmed the configured UID and restoration of baseline NFC parameters. A user reported successful reader detection with a UID profile. Detection alone does not prove full Classic compatibility or acceptance by every access system. The parser accepts 4-, 7- and 10-byte UIDs; reader compatibility for every length has not been verified.

The app interface is currently in Traditional Chinese. Its minimum SDK of 33 does not imply compatibility with every Android 13+ phone.

### Build

Install **JDK 17+**, **Python 3**, Android SDK **Platform 35** and **Build Tools 35.0.0**. Ensure `java`, `javac`, `jar` and `keytool` are on `PATH`.

```sh
python tools/build_app.py --sdk /path/to/Android/Sdk
```

Alternatively set `ANDROID_SDK_ROOT` and run `python tools/build_app.py`. Use `--build-tools` to select another installed Build Tools directory. Output: `output/app/nfc-cards.apk`.

The script uses local SDK tools without Gradle or automatic downloads. It generates a development signing key under `app/signing/`; keep that key to install future builds as updates. OEM methods are invoked reflectively, so no extracted phone framework or vendor binaries are required in the repository. Runtime access still depends on the firmware.

These are **debuggable development builds**, not hardened production releases. Android app storage isolation is used; application-level encryption is not implemented.

### Install and use

```sh
adb install -r output/app/nfc-cards.apk
adb shell pm grant local.nfc.cards android.permission.WRITE_SECURE_SETTINGS
```

The permission grant is a one-time setup for the installed app. Normal use does not require a continuing ADB session.

1. Enable NFC and open **NFC 卡片**.
2. Import JSON (`匯入 JSON`), scan a UID (`感應錄入`), or enter one manually (`手動錄入 UID`).
3. Select the profile and tap **啟用所選卡片**. Keep the phone unlocked and this screen in the foreground.
4. Tap **停止模擬並復原 NFC** to stop. Leaving the activity also attempts restoration.

A crash or force-stop can prevent cleanup. If NFC remains in an unexpected state, manually turn NFC off and on. Returning to the app attempts recovery. Use only profiles you are entitled to use.

### JSON format

See [the synthetic example](examples/uid-only.json). Required field: `uid`, a hexadecimal string with 4, 7 or 10 bytes; spaces and colons are accepted. Optional fields include `name`, `sak`, `atqa`, `ats`, `data` and extra metadata.

`data`, when present, is an array of at most 256 blocks, each containing 16 integer bytes (`0..255`). For a four-byte UID with block data, block 0 must contain the same UID and a valid XOR BCC. Imports are limited to 1 MiB. Validated files are saved as their original bytes with a SHA-256 filename; validation does not establish that a dump is complete or usable for emulation.

Real card dumps, keys, device logs, vendor framework files and signing keys are excluded.

### Parser check

Build a separate test APK with synthetic fixtures:

```sh
python tools/build_app.py --sdk /path/to/Android/Sdk --include-tests
adb push output/app/nfc-cards-tests.apk /data/local/tmp/nfc-cards-tests.apk
adb shell 'CLASSPATH=/data/local/tmp/nfc-cards-tests.apk app_process /system/bin local.nfc.cards.ParserSelfTest'
```

This checks parsing, exact byte preservation, hashing and rejection of malformed data against Android's `org.json`. It does not test radio behavior. See [research notes](docs/RESEARCH.md) for device validation and Classic limitations.

## 繁體中文

### 已實作功能

- 匯入卡片 JSON，逐位元組保存原檔，保留區塊資料、金鑰欄位與額外資訊。
- 手動輸入 UID，或感應 NFC-A 卡片取得 UID 等識別資訊；感應錄入不會讀取 Classic 扇區。
- 選擇已保存的卡片，透過手機 OEM NFC 介面套用 UID。
- 停止或離開畫面時復原 NFC；回到畫面時重新啟用先前已開啟的卡片。
- 資料保存在 App 私有儲存空間；不要求網路權限，並停用 Android 備份。

**完整保存卡片檔案，不等於將扇區資料和金鑰寫入 NFC 晶片。** 目前僅套用 UID，使用實測手機的 NFC-A／ISO-DEP 參數，包括 SAK `0x20`。需要 Classic SAK `0x08`、Crypto1 驗證或扇區內容的讀卡機不在目前支援範圍內。

### 相容性與驗證範圍

已在 **Motorola edge 70／Android 17／ST54L** 測試，使用原廠韌體、未解鎖 bootloader、無 root。功能依賴特定手機與韌體的 OEM 介面，並非通用 Android HCE；其他裝置可能沒有介面，或即使授權仍無法呼叫。

控制器讀回已確認 UID 設定和停止後的參數復原。使用者亦回報一組 UID 可以被讀卡機感應；這不代表完整 Classic 模擬，也不保證所有門禁都會接受。解析器接受 4、7、10 bytes UID，各種長度的實際讀卡機相容性尚未全部驗證。

App 介面目前為繁體中文。最低 SDK 為 33，但不代表所有 Android 13 以上手機都能使用。

### 建置、安裝與使用

準備 **JDK 17 以上、Python 3、Android SDK Platform 35、Build Tools 35.0.0**，並將 `java`、`javac`、`jar`、`keytool` 加入 `PATH`。

```sh
python tools/build_app.py --sdk /你的/Android/Sdk
adb install -r output/app/nfc-cards.apk
adb shell pm grant local.nfc.cards android.permission.WRITE_SECURE_SETTINGS
```

也可設定 `ANDROID_SDK_ROOT` 後直接執行建置。腳本使用本機 SDK，不依賴 Gradle，也不會自動下載檔案。產物位於 `output/app/nfc-cards.apk`；開發用簽章私鑰位於 `app/signing/`，請自行保留以便之後覆蓋更新。原始碼以反射呼叫 OEM 方法，不需把手機 framework 或廠商二進位檔放入公開庫；能否執行仍取決於韌體。

目前為**可偵錯的開發版本**，尚未經正式產品強化。資料使用 Android App 儲存隔離，未另外實作檔案加密。

安裝後只需一次 ADB 授權，平常使用不必持續連接電腦。

1. 開啟手機 NFC，啟動 **NFC 卡片**。
2. 匯入 JSON、感應錄入 UID，或手動輸入 UID。
3. 選擇卡片後按 **啟用所選卡片**，保持手機解鎖並停留在此畫面。
4. 按 **停止模擬並復原 NFC** 停止；離開畫面也會嘗試復原。

若 App 當機或被強制停止，清理程序可能無法完成；請手動關閉再開啟 NFC。再次進入 App 時也會嘗試復原。僅使用你有權使用的卡片資料。

### 匯入格式與測試

[合成範例](examples/uid-only.json) 不含真實卡片資料。`uid` 為必要欄位，接受 4、7、10 bytes 十六進位值，可使用空格或冒號分隔；其餘可保存 `name`、`sak`、`atqa`、`ats`、`data` 及額外欄位。

`data` 最多 256 個區塊，每塊必須為 16 個 `0..255` 整數。四位元組 UID 的卡片若包含區塊資料，block 0 的 UID 和 XOR BCC 必須正確。檔案上限為 1 MiB，通過檢查後保留原始位元組，以 SHA-256 命名；通過匯入檢查不代表卡片內容完整或可以完整模擬。

上方 **Parser check** 提供合成資料測試指令，檢查解析、原檔保存、雜湊及錯誤資料拒絕；不會驗證無線感應。真實卡片、金鑰、手機紀錄、廠商 framework 與簽章私鑰均不納入公開庫。更多實機觀察見[研究紀錄](docs/RESEARCH.md)。

## License / 授權

[MIT](LICENSE). Motorola and MIFARE are trademarks of their respective owners. This is an independent project.
