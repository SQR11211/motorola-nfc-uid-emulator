# Research notes / 研究紀錄

## English

These observations concern a Motorola edge 70 running Android 17 with an ST54L NFC controller. They do not establish support on other phones or firmware. Raw captures and real card records are not distributed.

### UID interface and validation

The tested framework exposes NfcAdapter.getNfcOemExtension(), whose emulateNfcTechnologyATag method accepts an enable flag, two SENS_RES bytes, SAK, a UID byte array, a RATS configuration byte and historical bytes. The app calls this OEM interface after WRITE_SECURE_SETTINGS is granted through ADB.

The tested arguments retain the phone's baseline parameters: SENS_RES 04 00, SAK 20, RATS configuration 70 and empty historical bytes. The imported card's SAK/ATQA are not replayed. These constants and the OEM interface are device specific.

An earlier raw configuration attempt returned success at the upper layer while the controller reported an error. Verification therefore used successful NCI CORE_GET_CONFIG responses to confirm the configured UID, rather than relying on an API return value. Controller readback also confirmed restoration after stopping and leaving the activity.

A user separately reported reader detection with a UID profile. This is distinct from an RF capture of the anticollision exchange or proof of Classic authentication.


The published source invokes OEM methods through reflection to remove compile-time dependencies on extracted framework files. APK compilation and signature verification passed locally; this packaging revision has not yet been rerun on the handset. The earlier hardware results concern the same OEM operation in the preceding build.

### Restoration

The app serializes NFC operations and records a pending session before applying the UID. Normal pause/stop cycles NFC off and on; returning to the foreground reapplies an enabled selection. A saved session marker triggers recovery after interrupted execution.

Android can terminate an app without completing lifecycle callbacks. Manual NFC off/on remains the recovery path if automatic cleanup cannot run. Changing NFC state can interrupt other NFC operations.

### Full MIFARE Classic limitations

Imported JSON is an archive in private app storage. The app does not send sectors or keys to an emulator backend and does not implement Crypto1 authentication, Classic memory reads/writes or value operations.

Firmware inspection found suggestive names such as ST_PROP_EMULATE_NFC_A_CARD_2, but the inspected path selected NDEF/NFCEE routing, not a general Classic sector-memory interface. A token callback was a notification/collection mechanism rather than a complete card-image loader. Other raw-command paths involved authentication and secure-element flows; no usable complete Classic provisioning/emulation backend was established.

Android's standard HostApduService handles ISO-DEP APDUs, not a raw Classic authentication/memory state machine. Adding an HCE service alone would not supply the missing backend.

### Evidence and tools

- Local validation checked document-picker import and exact original-byte/hash preservation.
- UID activation, activity pause/resume and explicit stop were checked with controller readback.
- Synthetic parser tests cover block preservation, hashing and malformed input rejection.
- Physical reader detection was reported by the user for a UID profile.
- Full Classic authentication, sector emulation and broad device/UID-length compatibility remain unverified or unimplemented.

The helper tools/decode_nfc_control.py decodes the tested compressed dumpsys nfc NFCSNOOP format and extracts the latest successful NFC-A configuration response. Other firmware may use another format. Captures can contain identifiers and unrelated NFC traffic; treat them as private.

## 繁體中文

本紀錄來自 Motorola edge 70／Android 17／ST54L 的觀察，不保證其他手機或韌體具備相同能力。原始擷取紀錄與真實卡片資料不公開。

### UID 介面與驗證

實測系統提供 NfcAdapter.getNfcOemExtension()，其 emulateNfcTechnologyATag 方法接受啟用旗標、兩個 SENS_RES 位元組、SAK、UID 陣列、RATS 設定及歷史位元組。App 經一次 ADB 授予 WRITE_SECURE_SETTINGS 後呼叫此 OEM 介面。

目前保留手機基準參數：SENS_RES 04 00、SAK 20、RATS 設定 70，以及空白歷史位元組；不會照搬來源卡片的 SAK／ATQA。這組常數與 OEM 介面皆依賴實測裝置。

先前曾出現上層 raw API 回傳成功、控制器實際拒絕的情況，因此不能僅依 API 回傳值判定成功。本機以成功的 NCI CORE_GET_CONFIG 回應確認 UID，亦確認停止及離開畫面後參數復原。

使用者另回報一組 UID 可被讀卡機感應。這項回報不同於擷取空中防碰撞封包，也不等於完成 Classic 驗證。


公開原始碼改以反射呼叫 OEM 方法，以移除建置時對手機 framework 檔案的依賴。本機已通過 APK 編譯與簽章驗證；這次建置調整尚未重新上機測試，先前硬體驗證結果來自前一版本所呼叫的相同 OEM 操作。

### 復原機制

App 依序執行 NFC 操作，並在套用 UID 前保存工作階段標記。正常停止或離開畫面時關閉再開啟 NFC；回到畫面時重新套用已啟用的卡片。異常中斷後再次進入 App，會依標記嘗試復原。

系統可能直接終止程序而不完成生命週期回呼，因此仍保留手動關閉再開啟 NFC 的復原方式。切換 NFC 狀態也會中斷其他 NFC 操作。

### 完整 MIFARE Classic 的缺口

匯入 JSON 僅存於 App 私有空間；目前沒有將區塊或金鑰送入完整模擬後端，也未實作 Crypto1 驗證、記憶體讀寫及 value operation。

檢視韌體時雖找到 ST_PROP_EMULATE_NFC_A_CARD_2 等名稱，已查明的路徑是在選擇 NDEF／NFCEE routing，並非通用 Classic 扇區記憶體介面。Token callback 是通知／收集機制，不是完整卡片映像載入器；其他 raw 指令路徑涉及驗證與安全元件，尚未建立可用的完整 Classic 配置及模擬後端。

標準 Android HostApduService 處理 ISO-DEP APDU，不能單靠新增 HCE Service 補上 Classic 的驗證與記憶體狀態機。

### 驗證範圍與工具

- 已在本機驗證透過系統檔案選擇器匯入真實 JSON，並保持原始位元組與雜湊一致。
- 已以控制器讀回檢查 UID 套用、前景／背景切換與停止後復原。
- 合成資料測試涵蓋區塊保存、雜湊與不合法資料拒絕。
- 使用者回報一組 UID 可以被讀卡機感應。
- 完整 Classic 驗證、扇區模擬及廣泛手機／UID 長度相容性尚未驗證或尚未實作。

tools/decode_nfc_control.py 可解析實測版本 dumpsys nfc 的壓縮 NFCSNOOP 記錄，取出最新成功的 NFC-A 設定回應。其他韌體格式可能不同；記錄可能包含卡號及其他 NFC 流量，請勿直接公開。
