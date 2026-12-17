# Android 插畫與圖標

以奶油白、蜜桃、乾燥玫瑰與鼠尾草色為主。雙貓與可養的小貓使用帶紙感的插畫 PNG；功能圖標使用柔和粉彩、圓潤可可色描邊的原創圖案。

## 0.6.0 示範畫面

在歡迎頁選「先看看示範」，從首頁輕點自己的貓可以換心情，點另一半的貓可以送出安撫。選「寵物」進入房間，上方可切換貓狗。左右輕撫動物可以摸摸，上下滑動可查看任務。

<img src="images/pet-room-060.png" width="720" alt="首頁的雙貓花園、心情選擇、橘貓撲逗貓棒與柴犬接飛盤">

[查看桌面圖示及舊版介面](images/artwork-preview.png)

## 貓咪與桌面圖示

素材位於 `android/app/src/main/res/drawable-nodpi/`，由本次影像生成工具製作，再做裁切、縮放與 Android 素材打包，沒有外部圖片連線：

| 檔案 | 用途 |
| --- | --- |
| `home_cream_*.webp`、`home_tabby_*.webp` | 首頁雙貓各有 21 種當日心情與一種預設表情 |
| `couple_cats.png` | 透明底雙貓吉祥物，1104 × 789 |
| `cat_coats.png` | 15 種毛色的坐姿，包含品種選單的預覽 |
| `cat_eating.webp`、`cat_grooming.webp`、`cat_sleeping.webp` | 同一批小貓的低頭吃飯、抬掌理毛和蜷睡姿勢 |
| `cat_lean.webp`、`cat_low.webp`、`cat_crouch.webp` | 前傾、壓低身體到側身伏地，銜接進食和起跳 |
| `cat_playing.webp` | 15 種毛色的側身跳撲姿勢，四肢分別依玩具的動作移動 |
| `petting_hand.webp` | 摸摸時從右上方伸入並撫過貓頭的手 |
| `ic_launcher_foreground.png` | 1080 × 1080 的 adaptive icon 前景，中央保留安全留白 |
| `ic_launcher_monochrome.png` | 相同構圖的透明單色遮罩，支援 Android 主題圖示 |

圖集前 15 格以左至右、上至下對應 `Pet.coats` 的橘貓、灰貓、白貓、黑貓、三花、賓士、虎斑、橘白、乳牛、玳瑁、美短、英短、摺耳、暹羅、布偶。第 16 格不使用。八張圖集皆為 1280 × 1280，每格 320 × 320。落地基線在每格第 286 像素附近。

`PaintedCat.kt` 裁切並快取目前品種的單格插畫，動畫分開控制耳尖、眼瞼、下顎、前掌和尾巴。姿勢切換時以耳、眼、下巴、肩、臀與前掌的位置對齊插畫。更新圖集時，用已安裝 NumPy 和 Pillow 的 Python 3 執行 `python3 android/tools/generate_cat_pose_mesh.py`，一併更新 `res/raw/cat_pose_mesh.bin`。

## 狗狗與房間

`dog_paintings.xml` 依 `Pet.dogBreeds` 排列 15 個品種，最後一格為黃金獵犬與貴賓犬的混種。每組各有站立、低頭吃飯、睡覺、邀玩、跨步、跳躍和伸展七種姿勢。換圖時需同時確認 `PaintedDog.kt` 的眼睛、嘴巴與腳掌座標，讓飛盤和球在接住時貼合嘴部。

`PetPlayback.kt` 協調照顧動作。貓狗跳到一半時選擇其他動作，會先落地，再接續最後一次選擇。每一格只繪製一隻動物。`pet_item_*.webp` 讓選單和房間中的道具使用相同圖案。日夜房間使用 `pet_room_*.webp`，首頁花園使用 `home_meadow_*.webp`。

## 介面圖標

`IllustratedIcon.kt` 提供兩個共用入口：

```kotlin
IllustratedIcon(symbol, modifier, contentDescription)
drawIllustratedSymbol(androidCanvas, symbol, left, top, size)
```

後者讓地圖標記、通知與桌面小工具頭像沿用同一套圖案。所有圖案使用反鋸齒繪製，不用字型畫 emoji。心情、安撫、天氣、星座、貓咪用品與動物頭像都有對應圖案。

既有 `emoji:` 頭像和 catalog 的 emoji 字串仍是資料識別值，更新後以插圖呈現，不需要資料庫升級或重設頭像。使用者自己的照片、文字、訊息與備忘錄內容保留。

## 驗證

`PetIllustrationTest` 會核對每組狗狗的圖集順序和混種外觀。`PetMotionContinuityTest` 與 `CatSilhouetteTest` 檢查動作中斷和貓咪輪廓。打包後也要在 Android 模擬器開啟安裝版，從「先看看示範」進入首頁與寵物房，確認啟動及觸控操作。

沿用 `CatsScreensTest`、`PetScreensTest`、`MoreMoodsScreensTest` 等畫面測試產生截圖，檢查圓形／圓角方形／單色桌面圖示、15 種毛色、成長配件、照顧狀態，以及深色、小螢幕和大字體畫面。貼圖載入失敗、動物頭像選擇和地圖定位按鈕另有可讀的協助工具名稱。
