# CHANGELOG - HCMC Bus Tracker

Toàn bộ các mốc phát triển, thay đổi kiến trúc và tính năng của ứng dụng theo từng phiên bản.

---

## [1.3.1] - 2026-12-29
### Phát hành chính thức v1.3.1 (`versionCode = 7`) — Saigon Transit 3.0, Chỉ đường Địa chỉ Cụ thể, Báo xe Theo Biển số & Cập nhật trong Ứng dụng

#### Tính năng & Cải tiến nổi bật (v1.2.0 → v1.3.1):
- **Tái thiết kế toàn diện giao diện Saigon Transit 3.0 trên 14 màn hình (`:core-designsystem` & toàn bộ `:feature-*`):**
  - Định danh màu mới **Indigo/Navy** làm màu thương hiệu chủ đạo; tách màu **Xanh lá (Green)** riêng cho trạng thái phương tiện trực tiếp (`LIVE` / `ACTIVE`), hỗ trợ đầy đủ Light & Dark Theme.
  - Thay thế cấu trúc 5 tab cũ bằng kiến trúc điều hướng 14 màn hình (`TransitRoutes` & `TransitNavigationShell`): Trang chủ tinh gọn, Tìm đường A→B, Chi tiết lộ trình, Bản đồ tổng quan, So sánh 2 tuyến, Danh sách tuyến, Chi tiết tuyến, Danh bạ trạm, Dự báo trạm, Tìm kiếm, Quanh đây (`Nearby`), Đã lưu (`Saved`), Theo dõi phương tiện (`VehicleTracking`) và Cài đặt (`Settings`).
- **Chỉ đường A→B từ địa chỉ cụ thể kết hợp giờ xe buýt trực tiếp (`:core-routing`, `:feature-journey`, `:core-network`):**
  - Bổ sung tìm kiếm địa chỉ TP.HCM miễn phí (không cần Google API key) qua OpenStreetMap **Nominatim** (số nhà/tên đường) và **Photon** (địa danh/POI), giới hạn phạm vi TP.HCM, có bộ đệm LRU 40 truy vấn và fallback sang Android `Geocoder` / ghim trên bản đồ (`MapPointPickerScreen`).
  - Nâng cấp `JourneyLiveEtaEnricher` thu thập tối đa **3 chuyến xe thực tế sắp tới trạm đón** (`UpcomingBusDeparture`), hiển thị giờ khởi hành & đếm ngược trực tiếp kiểu Google Maps trên `JourneyItineraryCard` và dòng thời gian chi tiết `JourneyDetailScreen` (địa chỉ đi/đến, hướng đi bộ 8 hướng la bàn, nút `"Báo xe đến"` 1 chạm, tự mở rộng bán kính đi bộ lên `1.5 km` ở ngoại thành khi cần).
- **Tối ưu Dự báo trạm & Thông báo xe đến chọn biển số cụ thể (`:feature-prediction`, `:feature-search`):**
  - Giới hạn hiển thị gọn mặc định **4 xe/tuyến** trên `StopPredictionScreen` kèm nút xổ xuống xem toàn bộ danh sách xe đang chạy.
  - Thêm bảng **`StopWatchPickerSheet`** cho phép chọn **tuyến**, chọn **tất cả xe** hoặc **chọn biển số xe cụ thể**, và ngưỡng báo trước **`2 / 5 / 10 phút`** (mở từ danh bạ trạm `StopsScreen`, `StopPredictionScreen`, `JourneyDetailScreen` và `VehicleTrackingSheet`), vận hành qua `SmartTransitWatchService` với chu kỳ polling thích ứng.
- **So sánh 2 tuyến (`:feature-compare`) & Kiểm tra cập nhật trực tiếp (`:core-updater`):**
  - Thêm màn hình so sánh trực quan 2 tuyến xe buýt trên cùng bản đồ (đoạn trùng, trạm chung/riêng, các chỉ số thực tế).
  - Thêm module `:core-updater` kiểm tra bản phát hành mới từ GitHub Releases qua `release-manifest.json` với ETag `If-None-Match` và xác thực 3 lớp (SHA-256, Package ID / anti-downgrade, chữ ký số).
- **Khắc phục sự cố & Tinh chỉnh qua kiểm thử máy thật (Xiaomi Mi 10S):**
  - Sửa triệt để lỗi crash khi bấm **Tìm đường** do R8 tối ưu hóa tham số `@Inject` của `HybridAddressSearchRepository` (`app/proguard-rules.pro`) và chuyển tải dữ liệu tĩnh sang `Dispatchers.IO`.
  - Sửa 3 chi tiết hiển thị phát hiện trên máy thật (`"Chọn bản đồ"` 1 dòng, tách thanh nhắc phóng to bản đồ không đè nút `"Theo dõi 2 xe"`, chuẩn hóa câu `"Xe sắp đến (< 1 phút)"`).

#### Hạn chế còn tồn tại ở phiên bản 1.3.1 (Known Limitations):
- **Tìm kiếm địa chỉ cụ thể còn hạn chế độ phủ:** Do hiện tại bản phát hành không tích hợp Google Places API key trả phí và chủ yếu dựa vào cơ sở dữ liệu mở OpenStreetMap (Nominatim/Photon) kết hợp Android `Geocoder`, nên **kết quả địa chỉ đôi khi chưa rõ ràng, còn thiếu nhiều số nhà, hẻm nhỏ, cửa hàng hoặc địa điểm mới** so với Google Maps hay MultiGo.
- **Giải pháp tạm thời & định hướng:** Trong trường hợp chưa tìm thấy địa chỉ mong muốn bằng văn bản, người dùng nên bấm **`Chọn bản đồ`** để ghim tọa độ chính xác; lộ trình phiên bản kế tiếp sẽ tập trung mở rộng cơ sở dữ liệu địa chỉ/POI và nâng cấp chất lượng geocoding tại TP.HCM.
- **Đường đi bộ:** Khoảng cách, thời gian và hướng đi bộ hiện là ước tính theo đường chim bay có hệ số uốn lượn và la bàn 8 hướng, chưa phải chỉ dẫn từng ngã rẽ theo mạng lưới vỉa hè.

#### Kiểm thử & Đóng gói (Verified v1.3.1):
- **14 modules unit tests (`testDebugUnitTest`):** **65 suites / 373 tests — 100% PASS** (`0` failures, `0` errors, `0` skipped).
- **Nghiệm thu máy thật:** Đã cài đặt và kiểm thử trực tiếp trên **Xiaomi Mi 10S** (`M2102J2SC`, Android 13, `1080×2340`) với `0` crash.
- **Release APK (R8 + Resource Shrinking):** `HCMC-Bus-Tracker-v1.3.1-release.apk` (`47,393,919` bytes / `45.20 MB`, `versionCode = 7`, `versionName = "1.3.1"`, SHA-256: `7F00A81AF6B0FBF394B9EAEB93B362EA42E734F0011621A58E14EF8478F16668`, `0` tracker SDK, không dùng `ACCESS_BACKGROUND_LOCATION`).

---

## [1.2.0] - 2026-11-26
### Release Candidate v1.2.0 (`versionCode = 3`) — Smart Journey Planner, Live ETA & Dual Vehicle Tracking

#### Tính năng nổi bật (Added / Improved):
- **Feature A — Smart Journey Planner (A -> B):** Thêm module `:core-routing` và `:feature-journey` với bộ dựng đồ thị `TransitGraphBuilder` (`5,886` điểm dừng, `337` biến thể tuyến, `13,652` đoạn tuyến, `12,534` chuyển tuyến đi bộ, chặn `65` cặp rào cản đường thủy) và thuật toán Frequency-adapted RAPTOR (`JourneyPlannerEngine`) hỗ trợ 0–2 chuyển tuyến, 4 tiêu chí sắp xếp, khử trùng lặp mẫu tuyến, lọc hỗ trợ tiếp cận, chọn điểm A/B qua GPS RAM-only / Room / Android `Geocoder` / `MapPointPickerScreen`, hoán đổi A <-> B và xem chi tiết dòng thời gian (`JourneyDetailScreen`).
- **Feature B — Live ETA & Transfer Intelligence:** `JourneyLiveEtaEnricher`, `WaitingTimeResolver`, `StopArrivalEstimator`, và `DynamicJourneyMonitor` (với hysteresis) tính tổng thời gian cộng dồn chính xác, phân tầng 4 nguồn thời gian chờ theo dữ liệu thật (không tự bịa lịch chạy), hiển thị `EtaConfidence` và `TransferRisk`.
- **Feature C — Dual Vehicle Tracking:** Theo dõi 2 xe đồng thời qua một vòng polling chung duy nhất (`GlobalPollingCoordinator` + `SharedStopCoalescer`), phân biệt marker Emerald `"1"` & Sapphire `"2"`, `SIGNAL_LOST` độc lập từng slot, chế độ camera `Xem Xe 1` / `Xem Xe 2` / `Hiện cả 2` tự nhả khi người dùng chạm bản đồ, và bảng so sánh dữ liệu thật (`DualVehicleComparisonSheet`, `DualVehiclePickerSheet`).
- **Feature D & E — Modern Transit Intelligence UI/UX & Bản đồ hành trình:** Bổ sung `LocalIsDarkTheme` sửa lỗi Light/Dark thủ công, cập nhật container tokens Emerald/Sapphire, `tabularNumbers()`, `ConfidenceBadge`, `JourneySummaryStrip`, `TimelineStepNode`, điều hướng 5 tab, thẻ Home `"Bạn muốn đi đâu?"`, tìm biển số phản ứng theo `ActiveFleetRegistry.fleetVersion`, phủ đường đi bộ nét đứt / tuyến xe nét liền + `JourneyMapHudCard` qua `JourneyMapGeoJsonConverter` & `MapLayerManager`.
- **Nền tảng & Bảo mật:** Room schema v3 -> v4 (`MIGRATION_3_4` lưu `cached_timetables`, `cached_trips`), sửa chip `"1.5 km"` & `10s..60s` trên `PersonalScreen`, nối tùy chọn thông báo người dùng và kiểm tra quyền `POST_NOTIFICATIONS` + `SecurityException` trong `BusTrackingForegroundService`, mở rộng kiểm tra ký release cho `bundleRelease`/`signReleaseBundle`.

#### Kiểm thử, Lint & Đóng gói (Verified RC 1.2.0):
- **11 modules unit tests:** `54` suites / `304` tests — **100% PASS** (`0` failures, `0` errors, `0` skipped).
- **11 modules Android Lint (`lintDebug`):** `0` errors.
- **Hiệu năng dữ liệu EBMS thực (`ebms-20261112-0525`):** Dựng đồ thị `1,199 ms` (~`23.37 MB` heap delta); RAPTOR p50 `71 ms` (`max = 158 ms`); Live-ETA offline fallback `17.78 ms`.
- **RC 1.2.0 Artifacts:**
  - `release-candidate/HCMC-Bus-Tracker-v1.2.0-release.apk` (`57,940,532` bytes, SHA-256: `B9F020BABDB531C59BA53ED8293C45DC61068E46C4331CBFDF031C15D0192C55`) — `apksigner` v2 `Verifies`.
  - `release-candidate/HCMC-Bus-Tracker-v1.2.0-release.aab` (`28,819,493` bytes, SHA-256: `5D0EAB2CEFFAA95AB33ACE62DA3A9CF6CB5EC132AAEC727A0F81065C428717BD`) — `jarsigner` `jar verified.`.

---

## [1.1.0] - 2026-11-22
### Phát hành chính thức v1.1.0 (Phase 7 – Phase 12 & Kiểm thử thiết bị thật)

#### Tính năng nổi bật & Nâng cấp (Added / Improved):
- **Gia cố & Tối ưu hóa Bản đồ & Vòng đời Polling (Lifecycle Hardening):**
  - Tích hợp `DisposableEffect(lifecycleOwner)` trong `MapScreen`, kiểm soát chặt chẽ `onMapResumed` và `onMapPaused`, dừng hoàn toàn luồng mạng/GPS polling khi chuyển tab hoặc đưa ứng dụng vào nền (background), triệt tiêu lãng phí tài nguyên và rò rỉ bộ nhớ.
  - Tối ưu hóa MapLibre vector map rendering mượt mà ở tần số quét 90Hz trên màn hình AMOLED.
- **Đồng bộ hóa & Chuẩn hóa Ngưỡng GPS Freshness:**
  - Đồng bộ thống nhất 4 trạng thái độ tươi GPS trên toàn bộ ứng dụng: `FRESH` ($\le 60$s), `SLIGHT_DELAY` ($60-120$s), `DELAYED` ($120-300$s), `STALE` ($> 300$s).
  - Tích hợp cờ cảnh báo `Tín hiệu GPS cũ` minh bạch trên các thẻ xe và luồng dự báo ETA.
- **Hệ thống Tìm kiếm Phương tiện Trực tiếp (`ActiveFleetRegistry`):**
  - Tra cứu biển số xe theo thời gian thực kết hợp chuẩn hóa biển số xe (`LicensePlateNormalizer`), cho phép tra cứu chính xác cả định dạng đầy đủ (vd: `50E-620.14`) hoặc 5 số cuối.
  - Lưu trữ lịch sử tìm kiếm tối đa 15 mục gần nhất, hỗ trợ xóa từng mục hoặc toàn bộ.
- **Màn hình Tuyến xe buýt & Lộ trình chi tiết:**
  - Nâng cấp danh mục 181 tuyến xe buýt TP.HCM với bộ lọc phân loại (Tất cả, Có trợ giá, Không trợ giá, Xe điện).
  - Chi tiết lộ trình hai chiều đi/về với danh sách trạm dừng tuần tự và liên kết trực tiếp sang bản đồ Tab 2.
- **Nâng cấp Giao diện Đa nền tảng (Material 3 Dynamic Theming):**
  - Hỗ trợ đầy đủ 3 chế độ: Theo hệ thống, Giao diện sáng (Light Theme) và Giao diện tối (Dark Theme) tối ưu màn hình AMOLED.

#### Sửa lỗi & Hoàn thiện Giao diện (Bug Fixes & UI Polishing):
- **UI-001 (ArrivalCard Speed Wrap):** Khắc phục lỗi ngắt dòng từng ký tự của giá trị tốc độ; đảm bảo tốc độ và đơn vị hiển thị liền khối trên 1 dòng duy nhất (`24 km/h`, `20 km/h`, `0 km/h`).
- **UI-002 (Route Title Ellipsis):** Bổ sung `TextOverflow.Ellipsis` cho tiêu đề và lộ trình tại `RouteCard`, `RouteDetailScreen`, `ArrivalCard` và `SearchScreen`, chấm dứt hiện tượng chữ bị cắt cụt đột ngột.
- **UI-003 (Stop Address Formatting):** Chuẩn hóa chuỗi địa chỉ trạm dừng, loại bỏ các dấu phẩy phân cách thừa hoặc nội dung hiển thị dở dang.
- **UI-004 (VehicleTrackingSheet Navigation Bar Inset):** Khắc phục lỗi thanh điều hướng hệ thống (Navigation Bar) che khuất nội dung Bottom Sheet bằng cách áp dụng padding an toàn `navigationBarsPadding()`.
- **UI-005 (Search Filter Chips Scrolling):** Chuyển đổi thanh bộ lọc tìm kiếm sang `LazyRow` cho phép cuộn ngang mượt mà khi có nhiều danh mục lọc.
- **UI-006 (VehicleSearchResultCard Collision):** Khắc phục triệt để hiện tượng dính chữ giữa tên điểm dừng và nút điều hướng "Xem trên bản đồ".
- **OBS-01 (StopPrediction TopAppBar Ellipsis):** Bổ sung `maxLines = 1` và `TextOverflow.Ellipsis` cho subtitle địa chỉ trạm dừng tại TopAppBar màn hình Dự báo, không che lấp nút Yêu thích và Làm mới.

#### Bảo mật & Gia cố Hệ thống (Security Hardening):
- **SEC-01 (App Sandbox Backup Protection):** Cấu hình `android:allowBackup="false"` trong `AndroidManifest.xml`, ngăn ngừa trích xuất dữ liệu trái phép qua ADB backup hoặc auto-backup không mã hóa.
- **SEC-02 (Enforce Strict HTTPS):** Khai báo tường minh `android:usesCleartextTraffic="false"`, từ chối và chặn ở cấp độ socket mọi kết nối mạng HTTP dạng cleartext không bảo mật.
- **Release Signing Enforcement:** Tích hợp kiểm tra bắt buộc thông tin ký số trong `app/build.gradle.kts`, từ chối tạo APK release nếu thiếu keystore hợp lệ.
- **Bảo vệ Secrets:** Toàn bộ keystore, passwords và `keystore.properties` được giữ bí mật cục bộ, loại trừ tuyệt đối khỏi Git.

#### Kiểm thử & Đóng gói (Verified & Packaged):
- Toàn bộ **42 test suites / 259 unit tests PASS (100%)** (`0` fail, `0` error, `0` skipped) trên 9 module: `:app`, `:core-model`, `:core-network`, `:core-database`, `:core-designsystem`, `:feature-map`, `:feature-prediction`, `:feature-route`, `:feature-search`.
- Nghiệm thu thực tế thành công 12/12 kịch bản vận hành trên thiết bị **Xiaomi Mi 10S** (`M2102J2SC`, Android 13 / HyperOS 1.0, 90Hz AMOLED, `440 dpi`).
- Đóng gói và ký Release APK chính thức: `release-candidate/HCMC-Bus-Tracker-v1.1.0-release.apk` (Dung lượng: `57,662,004 bytes`, SHA-256: `23E9BC1F2027E9E1B3F6D43DA93467A49000F09657BE850CEB5FD9FC59117AFC`).

---

## [1.0.0] - 2026-11-12
### Phát hành chính thức v1.0.0 (Phase 0 – Phase 12 & Kiểm thử thiết bị thật)

#### Tính năng nổi bật (Added / Improved):
- **Phase 12 – Redesign hiển thị phương tiện & trải nghiệm bản đồ (MultiGo Style):**
  - Thiết kế lại marker xe buýt dạng **Top-Down Bus Coach** (`VehicleMarkerBitmapFactory`) chuẩn kích thước `dp` trên mọi mật độ màn hình (`160–640 dpi`), phân biệt trạng thái bằng màu/viền/badge (`ACTIVE`, `DELAYED`, `STALE_OR_HELD`, `Selected` với halo hổ phách `58.8 dp`) và ẩn mũi hướng khi `hasValidHeading = false`.
  - Bổ sung `MapLayerManager` chuẩn hóa thứ tự Z 11 tầng (Route Casing/Line &rarr; Stop Clusters/Markers &rarr; Accuracy Circle &rarr; Normal/Selected Coaches &rarr; License Plate Labels &rarr; User Blue Dot).
  - Nhãn biển số 3 mức zoom (ẩn `< 13.0`, rút gọn `13.0..14.8`, đầy đủ `>= 14.8` hoặc xe đang chọn) với expression `step(zoom, ...)` tương thích MapLibre `11.5.2` `gl-native`.
  - Bổ sung `VehicleRenderDiffer`, `BearingSmoother` (xoay cung ngắn nhất qua `0°/360°`) và `VehicleOverlapResolver` + Material 3 `VehicleOverlapPickerSheet` chạm chọn cụm xe gần nhau (`44 dp`) không làm lệch GPS thật.
- **Phase 11 – Bù trễ GPS, Camera State Machine & Polling đa luồng:**
  - `PositionCompensationEngine` & `VehicleInterpolationEngine` bù trễ có kiểm soát và giữ vị trí cuối khi dữ liệu cũ.
  - `GlobalPollingCoordinator`, `AdaptiveConcurrencyController`, `SharedStopCoalescer` & `VehicleDataMerger` tối ưu tốc độ polling nhiều tuyến và gộp checkpoint dùng chung.
  - Camera State Machine (`IDLE`, `FOCUS_VEHICLE`, `FOLLOW_VEHICLE`, `USER_CONTROLLED`) và `VehicleTrackingInfoCard`.
- **Phase 0 – Phase 10 – Nền tảng cốt lõi & Nghiệp vụ TP.HCM:**
  - Dữ liệu hơn 130 tuyến & hơn 6.000 điểm dừng với Room Database v2 (`MIGRATION_1_2`), đồng bộ ngoại tuyến và bộ nhớ đệm.
  - Tìm kiếm tiếng Việt có/không dấu (`VietnameseNormalizer`), dự báo ETA theo trạm, thông báo đến trạm (`POST_NOTIFICATIONS`), giao diện Light/Dark/System.

#### Kiểm thử & Đóng gói (Verified):
- Toàn bộ **`36` suites / `191` unit tests PASS** (`0` fail, `0` error, `0` skipped) qua `.\gradlew.bat testDebugUnitTest --rerun`.
- Nghiệm thu thực tế trên **Xiaomi M2102J2SC** (Android 13, `1080×2340`, `440 dpi`).
- Đóng gói và ký Release APK (`APK Signature Scheme v2` hợp lệ): `HCMC-Bus-Tracker-v1.0.0-release.apk`.

#### Bảo mật (Security):
- Không đưa keystore, private key hoặc mật khẩu ký số (`keystore.properties`, `release-keystore/`, `*.jks`) vào Git.
