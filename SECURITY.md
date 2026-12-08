# Security and privacy / 安全與隱私

Imported JSON is saved verbatim in Android private app storage and may contain credentials. The app does not encrypt these files. Builds are debuggable and disable Android backup. Do not attach real dumps, keys, logs or screenshots containing identifiers to public issues.

The repository uses a source allowlist in .gitignore. Local output/, probe/, research/, root-level card files, generated binaries and signing keys are excluded. Review staged files before publishing.

Only UID emulation is implemented. Use profiles you are entitled to use. If NFC is left in an unexpected state after a crash or force-stop, manually turn NFC off and on.

本工具將匯入 JSON 原樣保存於 Android App 私有空間，檔案可能含有憑證。App 未另外加密檔案，目前建置可偵錯，並停用 Android 備份。請勿在公開 issue 附上真實卡片、金鑰、紀錄或含識別資訊的截圖。

.gitignore 僅允許指定原始碼與文件；本機 output/、probe/、research/、根目錄卡片檔案、產物及簽章私鑰均排除。每次發布前仍應檢查暫存區檔案。

目前僅實作 UID 模擬，僅使用你有權使用的卡片資料。若當機或強制停止後 NFC 狀態異常，請手動關閉再開啟 NFC。
