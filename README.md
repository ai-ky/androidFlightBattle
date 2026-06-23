# 《反彈空戰：Sky Rebound》Android 2D 橫向捲軸手遊

一款原生 Android Kotlin 開發的 2D 橫向捲軸飛機射擊手遊。本專案的一大特色是**可在 Windows 環境下，完全不依賴 Android Studio 與預裝 Java/SDK 環境**，透過一鍵腳本自動部署便攜式環境並完成 APK 打包與手機部署。

---

## 🎮 遊戲核心玩法與特色

1. **Parallax Scrolling (視差星空背景)**：使用 Canvas 動態繪製多層不同速度與透明度的星星，營造流暢的橫向飛行感。
2. **三軸感測反彈技能**：讀取手機加速度感測器（Accelerometer）。只要 X、Y、Z 任一軸向偵測到輕微的瞬時加速（搖晃手機），即可在玩家周邊發動半徑達 `0.5` 倍螢幕寬度的霓虹紫色反彈能量波。
   * **反彈判定**：將範圍內所有敵方紅色子彈轉化為玩家陣營（顏色變為霓虹紫，單發傷害提升為 2），並**自動尋路重定向朝向最近的敵機/Boss 飛行**。
   * **衝擊波回饋**：發動時畫面會產生 250ms 的劇烈震動，並朝四周噴射出 35 個霓虹紫色發光星塵粒子，搭配動態上升的 PCM 合成音效。
3. **大規模殺傷武器 (Ultimate Bomb)**：點擊右下角 BOMB 按鈕，觸發全螢幕白光閃爍、強烈震動，直接清除所有敵方子彈與小怪，並對中型怪/Boss 造成重度傷害。
4. **三階段進化 Boss**：關卡進行到 150 秒後，雷霆母艦 (Thunder Carrier) 登場。擁有扇形擴散彈、鎖定追蹤彈以及**雷射預警主炮**（1秒紅色虛線預警，1.2秒寬高能雷射）。隨 HP 降低（<60%, <30%）會大幅提升攻擊頻率與彈幕密度。

---

## 🤖 AI 提示詞產出過程 (AI Prompting Strategy)

本專案的所有原始碼與打包配置皆是透過與 AI 協同開發產出。為確保在 Windows 命令行下 100% 編譯成功且不遺漏任何媒體檔案，我們採用了以下 **Prompt 策略**：

### 1. 「免外部素材」的 Canvas 向量繪製提示 (Prompt 1)
* **Prompt 核心**：`"請不要使用任何外部 .png 或 .xml 圖片資源。飛機、敵機、子彈、Boss 和背景全部改用 Android Canvas 原生繪製。請使用 Paint、Path 與 LinearGradient 等漸層工具，為玩家飛機設計出具有引擎噴焰、發光護罩的前衛向量外觀，並實作粒子爆炸擴散特效。"`
* **效果**：完全避免了因為找不到 drawable 素材而編譯失敗的問題，且向量渲染在不同解析度手機上皆能保持高流暢度與霓虹霓彩的科幻畫風。

### 2. 「免音檔依賴」的 AudioTrack 合成音效提示 (Prompt 2)
* **Prompt 核心**：`"專案不得包含任何 wav 或 mp3 音效檔。請透過 AudioTrack，以 ShortArray PCM 數據在執行期動態合成 8-bit 電子音效。射擊聲請使用高頻向下掃頻 (Sweep Down)，反彈聲使用向上掃頻 (Sweep Up)，爆炸聲使用隨機噪聲配合指數衰減。"`
* **效果**：省去了資源目錄加載的繁瑣配置，直接以純程式碼生成清脆悅耳的 8-bit 復古遊戲音效。

### 3. 「免 Android Studio」的便攜式環境打包提示 (Prompt 3)
* **Prompt 核心**：`"請為本專案撰寫一組 Windows PowerShell 腳本。如果本機沒有配置 JAVA_HOME 或 Android SDK，腳本必須自動調用 WebClient 從 Adoptium API 下載便攜式 JDK 17 zip 並解壓至專案目錄，並下載 Google 官方的 cmdline-tools 靜默同意 SDK 協議以安裝平台工具，最後寫入無 BOM 標記的 local.properties 並執行 gradlew.bat 打包。"`
* **效果**：產出了極具容錯與自癒性的 `build_apk.ps1`，真正實現了「一鍵打包」的極致體驗。

---

## 🛠️ Windows 命令列一鍵打包與安裝指南

本專案根目錄內含兩組 PowerShell 自動化腳本，供您在 Windows 終端機下一鍵執行：

### 1. 一鍵環境部署與打包 APK (`build_apk.ps1`)
不需要安裝 Android Studio、Java 或是配置任何環境變數。請在 PowerShell 視窗中執行：
```powershell
Set-ExecutionPolicy Bypass -Scope Process -Force
.\build_apk.ps1
```
* **腳本行為**：
  1. 自動檢查並在專案內 `.gradle/local-jdk` 部署免安裝 JDK 17。
  2. 自動檢查並在 `.gradle/local-sdk` 部署 Android SDK，並透過 `sdkmanager` 自動下載 `platform-tools`、`platforms;android-34` 與 `build-tools;34.0.0`。
  3. 自動產生排除 UTF-8 BOM 標記的 `local.properties`。
  4. 呼叫 Gradle Wrapper 編譯並輸出 APK。
* **APK 產出位置**：`app/build/outputs/apk/debug/app-debug.apk`

### 2. 一鍵安裝並啟動手機 App (`deploy_apk.ps1`)
在手機開啟 USB 偵錯並連線至電腦後，請執行：
```powershell
.\deploy_apk.ps1
```
* **腳本行為**：
  1. 自動定位本地的 `adb.exe`。
  2. 檢查連線狀態，若偵測到手機螢幕尚未授權（`unauthorized` 或 `authorizing`），會發出警示並中斷，引導您在手機上允許 USB 偵錯。
  3. 自動編譯最新代碼，並透過 `adb install -r` 覆蓋安裝。
  4. 透過 Android Monkey 自動在手機上啟動遊戲。
  5. 自動抓取並過濾 Logcat 的 SurfaceView 鎖定日誌，驗證 App 是否順利渲染。
