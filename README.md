# HCMC Bus Tracker

Ứng dụng Android tra cứu lộ trình, tìm đường xe buýt A→B, theo dõi vị trí xe trực tiếp và dự báo thời gian đến trạm tại Thành phố Hồ Chí Minh.

*An open-source, privacy-conscious Android application for tracking public transit buses, planning A→B journeys, comparing routes, and monitoring live arrival predictions in Ho Chi Minh City.*

---

## 1. TỔNG QUAN / OVERVIEW

Ứng dụng sử dụng nguồn dữ liệu công khai từ hệ thống EBMS của Trung tâm Quản lý Giao thông công cộng TP.HCM (`https://apicms.ebms.vn`), kết hợp nền tảng bản đồ số nguồn mở **MapLibre Native SDK** (`11.5.2`), bản đồ nền **OpenStreetMap / FPT STIS**, và tìm kiếm địa chỉ mở qua **OpenStreetMap Nominatim / Photon**.

- **Phiên bản hiện tại:** `v1.3.1` (`versionCode = 7`) — Xem lịch sử thay đổi đầy đủ tại [CHANGELOG.md](CHANGELOG.md).
- **Kiểm thử tự động:** **65 test suites / 373 unit tests PASS (100%)** trên 14 Gradle modules, `lintVitalRelease` passed.
- **Nghiệm thu thiết bị thật:** Đã cài đặt và kiểm thử trực tiếp trên **Xiaomi Mi 10S** (`M2102J2SC`, Android 13, `1080×2340`, 440 dpi, AMOLED 90Hz) với `0` crash.
- **Tải bản phát hành:** Tải APK chính thức đã ký số tại [GitHub Releases](https://github.com/thuanmazda/hcmc-bus-tracker/releases).

---

## 2. PHIÊN BẢN 1.3.1 — TÍNH NĂNG NỔI BẬT & HẠN CHẾ HIỆN TẠI

### ✨ Các nâng cấp nổi bật
- **Giao diện Saigon Transit 3.0 trên 14 màn hình (Indigo/Navy):** Định danh màu mới Indigo/Navy làm màu thương hiệu chủ đạo, tách màu xanh lá riêng cho trạng thái xe trực tiếp (`LIVE` / `ACTIVE`), hỗ trợ đầy đủ Light & Dark Theme với cấu trúc điều hướng mới (`TransitRoutes` & `TransitNavigationShell`).
- **Tìm lộ trình A→B từ địa chỉ cụ thể kết hợp giờ xe trực tiếp:** Động cơ RAPTOR (`:core-routing`, hỗ trợ 0–2 lần đổi tuyến) kết hợp dự báo trực tiếp EBMS (`JourneyLiveEtaEnricher`), hiển thị tối đa **3 chuyến xe thực tế sắp tới trạm đón**, hướng đi bộ 8 hướng la bàn, nút **`Báo xe đến`** 1 chạm và tự động mở rộng bán kính đi bộ lên `1.5 km` ở ngoại thành khi cần.
- **Dự báo trạm gọn gàng & Thông báo xe đến theo biển số cụ thể:** Giới hạn mặc định **4 xe gần nhất/tuyến** kèm nút xổ xuống xem danh sách đầy đủ; bổ sung bảng chọn **`Thông báo khi xe đến trạm`** (`StopWatchPickerSheet`) cho phép chọn tuyến, chọn tất cả xe hoặc **chọn biển số xe cụ thể** với ngưỡng báo trước **`2 / 5 / 10 phút`**.
- **So sánh 2 tuyến & Theo dõi 2 xe song song:** Màn hình so sánh trực quan 2 tuyến xe buýt trên cùng bản đồ (đoạn trùng, trạm chung/riêng) và theo dõi đồng thời 2 xe qua một vòng polling chung.
- **Kiểm tra cập nhật trực tiếp trong ứng dụng (`:core-updater`):** Tự kiểm tra bản phát hành mới từ GitHub Releases qua `release-manifest.json` (hỗ trợ ETag `If-None-Match`) và xác thực 3 lớp (SHA-256, Package ID / chống hạ cấp, chữ ký số).

### ⚠️ Hạn chế còn tồn tại ở phiên bản 1.3.1
- **Tìm kiếm địa chỉ cụ thể còn hạn chế độ phủ & độ chi tiết:** Do chưa sử dụng Google Places API trả phí mà dựa vào cơ sở dữ liệu mở OpenStreetMap (Nominatim/Photon) kết hợp `Geocoder` hệ thống, nên dữ liệu địa chỉ hiện **chưa rộng và rõ ràng bằng Google Maps hay MultiGo**; nhiều số nhà trong hẻm, cửa hàng hoặc địa điểm mới có thể chưa tìm ra.
- **Giải pháp thay thế tạm thời:** Khi tìm kiếm địa chỉ bằng văn bản chưa ra đúng điểm mong muốn, hãy bấm **`Chọn bản đồ`** để ghim tọa độ trực tiếp. Việc mở rộng nguồn dữ liệu địa chỉ/POI TP.HCM là ưu tiên nâng cấp cho các phiên bản kế tiếp.
- **Chặng đi bộ:** Quãng đường, thời gian và hướng đi bộ hiện là ước tính theo khoảng cách có hệ số uốn lượn + hướng la bàn 8 hướng, chưa phải chỉ dẫn rẽ chi tiết từng ngã tư.

---

## 3. HÌNH ẢNH NGHIỆM THU THỰC TẾ (V1.3.1 TRÊN XIAOMI MI 10S)

Toàn bộ ảnh chụp thực tế dưới đây được trích xuất trực tiếp từ thiết bị **Xiaomi Mi 10S** (`M2102J2SC`, Android 13, `1080×2340`, 90Hz AMOLED):

| Tìm lộ trình A→B & Giờ xe trực tiếp | Chi tiết Hành trình từ Địa chỉ Cụ thể | Giờ xe sắp tới trạm & Nút Báo xe đến |
| :---: | :---: | :---: |
| ![Kết quả tìm đường](docs/screenshots/v131_01_journey_results.png) | ![Chi tiết hành trình](docs/screenshots/v131_02_journey_detail.png) | ![Giờ xe sắp tới trạm](docs/screenshots/v131_03_live_departures.png) |

| Thông báo xe đến (Chọn biển số cụ thể) | Dự báo Trạm (Gọn 4 xe + Xổ xuống) | Danh bạ Trạm dừng & Nút Báo xe nhanh |
| :---: | :---: | :---: |
| ![Chọn biển số báo xe](docs/screenshots/v131_04_plate_watch_sheet.png) | ![Dự báo trạm](docs/screenshots/v131_05_stop_prediction.png) | ![Danh bạ trạm dừng](docs/screenshots/v131_06_stops_directory.png) |

---

## 4. TÍNH NĂNG CHÍNH / KEY FEATURES

### Tìm đường A→B & Bản đồ Trực quan
- **Chỉ đường đa chặng (`:core-routing`, `:feature-journey`):** Dựng đồ thị từ dữ liệu tĩnh EBMS (182 tuyến, 338 chiều, 6.412 điểm dừng), hỗ trợ 0–2 chuyển tuyến, lọc hỗ trợ tiếp cận, 4 tiêu chí sắp xếp, hoán đổi điểm đi/đến và hiển thị chặng đi bộ + tuyến xe trực tiếp trên bản đồ.
- **Marker xe buýt Top-Down Bus Coach & Bản đồ MapLibre:** Chuẩn kích thước `dp` trên mọi mật độ màn hình, xoay hướng mượt qua biên `0° / 360°`, nhãn biển số thích ứng 3 mức zoom, chọn cụm xe chồng lấn (`VehicleOverlapPickerSheet`) và thứ tự Z 11 tầng (`MapLayerManager`).
- **Bù trễ GPS & Polling đa luồng:** `PositionCompensationEngine`, `KalmanAlongRouteFilter` và `VehicleInterpolationEngine` phân loại độ tươi GPS (`FRESH`, `SLIGHT_DELAY`, `DELAYED`, `STALE`), bù trễ có kiểm soát trên polyline và cảnh báo minh bạch khi tín hiệu cũ.

### Tra cứu Tuyến, Dự báo ETA, So sánh & Thông báo
- **Danh mục 182 tuyến & 6.412 điểm dừng (`:feature-route`, `:feature-search`):** Tìm kiếm tiếng Việt có/không dấu (`VietnameseNormalizer`), tra cứu xe theo biển số (`ActiveFleetRegistry` + `LicensePlateNormalizer`), lọc phân loại tuyến và xem trạm gần điểm đã chọn (`NearbyScreen`).
- **So sánh 2 tuyến & Theo dõi 2 xe (`:feature-compare`, `:feature-map`):** Hiển thị đoạn trùng tuyến, trạm chung/riêng và theo dõi 2 xe song song trên một vòng polling chung.
- **Dự báo ETA & Thông báo theo biển số (`:feature-prediction`):** Hiển thị gọn 4 xe/tuyến kèm nút mở rộng, bật cảnh báo theo tuyến hoặc theo biển số cụ thể (`SmartTransitWatchService`, `POST_NOTIFICATIONS` Android 13+), lưu trạm/tuyến yêu thích (Room Database v5) và hỗ trợ giao diện Sáng / Tối / Theo hệ thống.

---

## 5. QUYỀN RIÊNG TƯ & BẢO VỆ DỮ LIỆU / PRIVACY & DATA PROTECTION

> 🛡️ **BÁO CÁO MINH CHỨNG AN TOÀN ĐỘC LẬP / INDEPENDENT VERIFICATION REPORT:**  
> Xem chi tiết báo cáo kiểm toán mã nguồn và quyền riêng tư tại:  
> 👉 **[BÁO CÁO KIỂM CHỨNG AN TOÀN & QUYỀN RIÊNG TƯ (SECURITY_AND_PRIVACY_AUDIT.md)](SECURITY_AND_PRIVACY_AUDIT.md)**

### Tóm tắt Kiểm chứng Phiên bản 1.3.1

| Hạng mục kiểm chứng | Kết quả đạt được | Minh chứng an toàn & quyền riêng tư |
|---|:---:|---|
| **Unit Test Suites (14 modules)** | **65 suites / 373 tests PASS** | `0` failures, `0` errors, `0` skipped |
| **APK Bytecode Scanner (DEX)** | **0 Trackers / 0 Ads** | 0 Firebase Analytics, 0 AdMob, 0 Facebook Ads, 0 Telemetry SDK |
| **Merged AndroidManifest Audit** | **Least Privilege** | Không sử dụng `ACCESS_BACKGROUND_LOCATION`, `allowBackup="false"`, `usesCleartextTraffic="false"` |
| **Release Signing & Integrity** | **Verified (v2)** | Ký bằng khóa phát hành chuẩn, xác thực SHA-256 & chữ ký khi tự cập nhật |
| **Secret Scanner** | **0 Findings** | Toàn bộ keystore, `keystore.properties` và secrets được loại trừ tuyệt đối khỏi Git |

### Cam kết quyền riêng tư
1. **Không yêu cầu tài khoản:** Không đăng ký, không đăng nhập, không thu thập hồ sơ người dùng.
2. **Quyền vị trí tối thiểu:** Chỉ sử dụng `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` khi người dùng chủ động định vị ở nền trước; không xin `ACCESS_BACKGROUND_LOCATION`, không ghi tọa độ người dùng vào database hay log.
3. **Dữ liệu cục bộ:** Trạm/tuyến yêu thích, lịch sử tìm kiếm và cài đặt chỉ lưu cục bộ trong Room Database trên thiết bị.
4. **Kết nối mạng HTTPS:** Giao tiếp trực tiếp qua HTTPS với cổng dữ liệu EBMS (`https://apicms.ebms.vn`), bản đồ OpenStreetMap / FPT STIS, dịch vụ geocoding mở OpenStreetMap Nominatim/Photon (khi người dùng gõ tìm địa chỉ) và GitHub Releases (khi kiểm tra cập nhật).
5. **Không quảng cáo & không theo dõi hành vi:** Không nhúng bất kỳ SDK quảng cáo hoặc phân tích hành vi nào.

---

## 6. KIẾN TRÚC 14 MODULES / PROJECT ARCHITECTURE

```mermaid
graph TD
    App[":app"] --> FeatureMap[":feature-map"]
    App --> FeatureJourney[":feature-journey"]
    App --> FeatureCompare[":feature-compare"]
    App --> FeatureRoute[":feature-route"]
    App --> FeatureSearch[":feature-search"]
    App --> FeaturePrediction[":feature-prediction"]
    App --> CoreUpdater[":core-updater"]

    FeatureJourney --> CoreRouting[":core-routing"]
    FeatureCompare --> CoreRouting
    FeatureMap --> CoreRouting
    FeatureMap --> CoreLocation[":core-location"]
    FeatureJourney --> CoreLocation

    CoreRouting --> CoreDatabase[":core-database"]
    CoreDatabase --> CoreNetwork[":core-network"]
    CoreDatabase --> CoreModel[":core-model"]
    CoreNetwork --> CoreModel
    CoreUpdater --> CoreNetwork
    FeatureMap --> CoreDesignSystem[":core-designsystem"]
    FeatureJourney --> CoreDesignSystem
    FeatureCompare --> CoreDesignSystem
    FeaturePrediction --> CoreDesignSystem
```

- **`:core-model`:** Domain models, `PositionCompensationEngine`, `KalmanAlongRouteFilter`, `ActiveFleetRegistry`, `LicensePlateNormalizer`, `SearchHistory`, `VehicleDataMerger`, `VietnameseNormalizer`.
- **`:core-network`:** Retrofit 2, OkHttp 3, Kotlinx Serialization, EBMS API, OSM Nominatim/Photon & Google Places DTOs, `GlobalPollingCoordinator`, `AdaptiveConcurrencyController`, `SharedStopCoalescer`, `BackgroundBudgetLimiter`.
- **`:core-database`:** Room Database v5, SQLite DAOs, `BusRepository`, `StaticDatasetManager`, `PassiveTransitCollector`.
- **`:core-location`:** `UnifiedLocationRepository`, `UserLocationFilterEngine`, `CompassSensorSource`.
- **`:core-routing`:** `TransitGraphBuilder`, `JourneyPlannerEngine` (RAPTOR), `JourneyLiveEtaEnricher`, `DynamicJourneyMonitor`, `RouteComparisonEngine`, `DualRouteLiveRaceCalculator`.
- **`:core-updater`:** `GitHubReleaseUpdateClient`, `ApkIntegrityVerifier`, `ApkDownloadInstaller`, `AppUpdateCoordinator`.
- **`:core-designsystem`:** Jetpack Compose Material 3 Saigon Transit 3.0 Design Tokens (Indigo/Navy + Green LIVE-only), Typography, Shapes, Components (Light & Dark).
- **`:feature-map`:** `HomeScreen`, `MapScreen`, `MapViewModel`, `NearbyScreen`, `VehicleTrackingScreen`, `MapPointPickerScreen`, `DualVehicleTrackingUi`, `VehicleInterpolationEngine`, `MapLayerManager`.
- **`:feature-journey`:** `JourneyPlannerScreen`, `JourneyDetailScreen`, `HybridAddressSearchRepository`, `JourneyAddressGeocoder`.
- **`:feature-compare`:** `CompareRoutesScreen`, `CompareRoutesMap`, `CompareRoutesViewModel`.
- **`:feature-route`:** Danh sách 182 tuyến, chi tiết lộ trình và biến thể lượt đi/lượt về.
- **`:feature-search`:** Tìm kiếm tuyến, trạm, biển số xe và Danh bạ trạm dừng (`StopsScreen`).
- **`:feature-prediction`:** Dự báo ETA thời gian thực (`StopPredictionScreen`, `StopWatchPickerSheet`), Đã lưu (`SavedScreen`), Cài đặt (`SettingsScreen`), `SmartTransitWatchService`.
- **`:app`:** Application (`HcmcBusTrackerApp`), Hilt DI, `MainActivity`, `TransitNavHost` & `TransitNavigationShell` (14 màn hình).

---

## 7. HƯỚNG DẪN BUILD & PHÁT TRIỂN / BUILD & DEVELOPMENT

- **Môi trường phát triển:** Android Studio Ladybug / Meerkat trở lên.
- **JDK:** Java 21 (sử dụng Android Studio JBR 21 hoặc OpenJDK 21).
- **Android SDK:** `compileSdk = 35`, `minSdk = 26` (Android 8.0 trở lên), `targetSdk = 35`.

### Kiểm thử Toàn bộ Unit Tests
```powershell
.\gradlew.bat testDebugUnitTest
```

### Kiểm tra Android Lint
```powershell
.\gradlew.bat lintDebug
```

### Đóng gói Release APK đã ký số
1. Cấu hình thông tin keystore trong `keystore.properties` (hoặc biến môi trường `HCMC_RELEASE_*`).
2. Biên dịch bản Release:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
*Tệp kết quả: `app/build/outputs/apk/release/app-release.apk`*

---

## 8. GIẤY PHÉP & NGUỒN TÀI NGUYÊN / LICENSES & ATTRIBUTIONS

- **Dữ liệu giao thông công cộng:** Cổng dữ liệu EBMS - Trung tâm Quản lý Giao thông công cộng TP.HCM (`buyttphcm.com.vn`).
- **Dữ liệu bản đồ & địa chỉ mở:** © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (Nominatim, Photon), FPT STIS.
- **Bộ công cụ hiển thị bản đồ:** [MapLibre Native SDK for Android](https://github.com/maplibre/maplibre-native) (`11.5.2`) - Bản quyền theo giấy phép nguồn mở BSD / Apache 2.0.
