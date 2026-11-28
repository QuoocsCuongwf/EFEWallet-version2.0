# Phân tích Hệ thống EFEWallet & Đặc tả Yêu cầu + Triển khai Phân hệ Admin

---

## 1. Tổng quan hiện trạng dự án (As-Is)

Dự án **EFEWallet-system** được xây dựng theo kiến trúc microservices gồm 5 module chính:

| Module | Công nghệ | Port | Vai trò hiện tại |
|---|---|---|---|
| `GatewayService` | Spring Cloud Gateway WebMVC (Java 21) | `8080` | Reverse proxy thuần túy, cấu hình CORS, chưa validate JWT |
| `AuthService` | Spring Boot 4, JPA, Redis, Kafka, gRPC | `8083` / gRPC `9091` | Đăng ký/đăng nhập, OTP qua Kafka, JWT, RBAC (User/Roles/Permissions) |
| `WalletService` | Spring Boot 4, JPA, Redis, Kafka, gRPC | `8084` / gRPC `9090` | Tạo ví, xem số dư, chuyển tiền (Pessimistic Lock + Idempotency), lịch sử giao dịch |
| `NotificationService` | Spring Boot 4, Kafka, JavaMail | `8085` | Lắng nghe Kafka (`auth-otp-events`, `wallet-transactions`), gửi email OTP |
| `EFE_Gui` | Next.js 16 (App Router), React 19, Tailwind v4, shadcn | `3000` | Giao diện ví người dùng (1 trang SPA qua state trong `WalletApp`), chưa có UI Admin |

### 1.1. Nền tảng Admin đã có sẵn trong mã nguồn
Hệ thống đã chuẩn bị sẵn khung nền cho Admin ở tầng Security & Data Model:
- **RBAC trong `AuthService`**:
  - Enum `AuthService/.../enums/Role.java` đã có `USER`, `ADMIN`.
  - Enum `AuthService/.../enums/Permission.java` đã định nghĩa sẵn 5 quyền Admin: `ADMIN_VIEW_ALL_WALLETS`, `ADMIN_VIEW_ALL_TRANSACTIONS`, `ADMIN_MANAGE_USERS`, `ADMIN_MANAGE_ROLES`, `ADMIN_MANAGE_PERMISSIONS`.
  - File `AuthService/src/main/resources/data.sql` đã seed sẵn role `ADMIN` (đủ 19 quyền) và tài khoản `admin@efewallet.local`.
  - `AuthService/.../config/SecurityConfig.java` đã bật `@EnableMethodSecurity` và khóa `/api/v1/admin/**` bằng `hasRole("ADMIN")`.
- **Model trong `WalletService`**:
  - `WalletService/.../config/SecurityConfig.java` đã khóa `/api/v1/admin/**` bằng `hasRole("ADMIN")`.
  - `WalletService/.../Enum/WalletStatus.java` đã có `ACTIVATE` và `LOCKED`.
  - `WalletService/.../enums/TransactionType.java` đã có sẵn `DEPOSIT`, `WITHDRAW`, `ADJUSTMENT`, `REFUND`, `TRANSFER`, `PAYMENT`, `RECEIVE`.
  - `WalletService/.../enums/TransactionStatus.java` đã có `PENDING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`.

### 1.2. Các lỗi/lỗ hổng nền tảng cần xử lý trước khi làm Admin

> **Cảnh báo:** Trong quá trình rà soát mã nguồn, phát hiện một số lỗi nghiêm trọng ảnh hưởng trực tiếp tới bảo mật Admin và toàn vẹn số dư. Cần khắc phục ở **Phase 0** trước khi đưa tính năng Admin vào vận hành:

1. **Khóa tài khoản không có tác dụng ngay**: `AuthService/.../security/JwtAuthFilter.java` không kiểm tra `user.isEnabled()`, nên user bị Admin khóa vẫn dùng JWT cũ cho tới khi hết hạn.
2. **Lệch tên JWT claim giữa 2 service**: `AuthService/.../security/JwtService.java` ghi claim `"roles"` (số nhiều), nhưng `WalletService/.../security/JwtAuthFilter.java` đọc `"role"` (số ít).
3. **Chuyển tiền không chặn khi thiếu số dư**: `WalletService/.../service/WalletService.java` (`debit()`) trả về `false` thay vì throw exception, và `TransactionService.java` không kiểm tra kết quả `debit()` — vẫn cộng tiền cho người nhận và đánh dấu `SUCCESS`.
4. **Rủi ro deadlock & self-transfer**: `TransactionService.java` chưa chặn tự chuyển cho chính mình và chưa lock 2 ví theo thứ tự ID cố định.
5. **Thiếu thông tin quyền ở `/api/v1/auth/me`**: `UserProfileResponse.java` chỉ trả về `firstName`, `lastName`, `email`, không có `id`, `roles`, `permissions`, `enabled` nên Frontend không biết user có phải Admin hay không.
6. **Gateway chưa có route Admin & thiếu `PATCH` CORS**: `GatewayService/src/main/resources/application.yaml` chưa route `/api/v1/admin/**`, và `CorsConfig.java` chưa cho phép method `PATCH`.
7. **Các lỗi phụ khác**: `logout()` bị lỗi blacklist `null` (do `JwtAuthFilter` đặt `credentials = null`); `AuthService` và `WalletService` đều chưa có `@RestControllerAdvice` xử lý lỗi chuẩn; `IdempotentAspect` đang hash `idemKey` thay vì request body.

---

## 2. Yêu cầu Nghiệp vụ cho phần Admin (Functional Requirements)

Các yêu cầu được thiết kế bám sát 5 quyền `ADMIN_*` đã có trong hệ thống và đặc thù của hệ thống ví điện tử:

### FR-1: Quản lý Người dùng (`ADMIN_MANAGE_USERS` — AuthService)
- **Xem danh sách người dùng**: Phân trang, sắp xếp theo ngày tạo, tìm kiếm theo `email`, `firstName`, `lastName`; lọc theo trạng thái (`enabled`) và `role`.
- **Xem chi tiết người dùng**: Thông tin cá nhân, danh sách role & permission, trạng thái kích hoạt, ngày tạo/cập nhật (Frontend kết hợp gọi thêm API lấy thông tin ví theo `userId`).
- **Khóa / Mở khóa tài khoản (`enabled = false / true`)**:
  - Bắt buộc nhập lý do khóa.
  - Khi khóa: xóa refresh token trên Redis, chặn ngay lập tức các request tiếp theo tại `JwtAuthFilter`.
  - **Ràng buộc an toàn**: Không cho phép Admin tự khóa chính tài khoản của mình.
- **Tạo tài khoản mới / Gán & gỡ Role cho User**:
  - Cho phép cấp hoặc thu hồi role (`USER`, `ADMIN`, hoặc role tùy chỉnh).
  - **Ràng buộc an toàn**: Không cho phép tự gỡ quyền `ADMIN` của chính mình hoặc gỡ `ADMIN` cuối cùng trong hệ thống.

### FR-2: Quản lý Vai trò & Quyền hạn (`ADMIN_MANAGE_ROLES`, `ADMIN_MANAGE_PERMISSIONS` — AuthService)
- **Danh sách & chi tiết Role**: Xem toàn bộ role và tập permission đi kèm.
- **CRUD Role**: Tạo role mới (ví dụ: `SUPPORT`, `AUDITOR`, `FINANCE_ADMIN`), đổi tên, cập nhật danh sách permissions cho role, xóa role tùy chỉnh.
- **Bảo vệ Role hệ thống**: Không cho phép xóa hoặc sửa tên 2 role mặc định `USER` và `ADMIN`.
- **Danh sách Permissions**: Xem toàn bộ danh mục quyền hiện có trong hệ thống để gán vào role.

### FR-3: Quản lý Ví (`ADMIN_VIEW_ALL_WALLETS` + quyền vận hành ví — WalletService)
- **Xem danh sách toàn bộ ví**: Phân trang, tìm kiếm theo `walletAddress` hoặc `userId`, lọc theo `walletStatus` (`ACTIVATE` / `LOCKED`), lọc theo khoảng số dư (`minBalance`, `maxBalance`).
- **Xem chi tiết ví**: Số dư, địa chỉ ví, trạng thái, thông tin khóa (nếu đang khóa), lịch sử giao dịch gần nhất của ví.
- **Khóa ví (`LOCKED`) / Mở khóa ví (`ACTIVATE`)**:
  - Ghi nhận `lockedReason`, `lockedBy` (adminUserId), `lockedAt`.
  - Khi ví ở trạng thái `LOCKED`, mọi giao dịch gửi/nhận tiền liên quan tới ví đều bị từ chối.
- **Nạp tiền (`DEPOSIT`) / Rút tiền (`WITHDRAW`) / Điều chỉnh số dư (`ADJUSTMENT`)**:
  - Hỗ trợ `Idempotency-Key` bắt buộc để tránh cộng/trừ tiền 2 lần khi mạng lag.
  - Bắt buộc nhập `description` (lý do/mã chứng từ) và tùy chọn `externalTransactionId` (mã giao dịch ngân hàng).
  - Mọi thay đổi số dư **bắt buộc** đi kèm 1 bản ghi `TransactionEntity` (không bao giờ update thẳng cột `balance` mà không có transaction).

### FR-4: Giám sát & Xử lý Giao dịch (`ADMIN_VIEW_ALL_TRANSACTIONS` — WalletService)
- **Tra cứu giao dịch toàn hệ thống**: Phân trang (max 50–100 dòng/trang), lọc kết hợp đa tiêu chí:
  - `status` (`PENDING`, `SUCCESS`, `FAILED`, `CANCELLED`, `REVERSED`)
  - `type` (`TRANSFER`, `DEPOSIT`, `WITHDRAW`, `REFUND`, `ADJUSTMENT`, ...)
  - `userId` (người gửi hoặc nhận) / `walletAddress`
  - Khoảng thời gian (`fromDate` → `toDate`)
  - Khoảng giá trị (`minAmount` → `maxAmount`)
- **Xem chi tiết giao dịch bất kỳ**: Bao gồm `idempotencyKey`, `externalTransactionId`, `fee`, `currency`, `description`, thời gian tạo/cập nhật.
- **Hoàn tiền / Đảo giao dịch (`REFUND` / `REVERSED`)**:
  - Chỉ áp dụng cho giao dịch `TRANSFER` đang ở trạng thái `SUCCESS` và chưa từng được đảo.
  - Kiểm tra số dư ví nhận đủ để hoàn trả; thực hiện lock 2 ví theo thứ tự chuẩn, chuyển ngược tiền, tạo 1 giao dịch mới loại `REFUND` tham chiếu tới giao dịch gốc, và cập nhật giao dịch gốc sang `REVERSED`.
  - Có `Idempotency-Key` và ghi nhận lý do.

### FR-5: Dashboard Thống kê Tổng quan (Analytics)
- **Chỉ số người dùng** (từ `AuthService`): Tổng số user, số user đang hoạt động / bị khóa, số user mới trong 7/30 ngày.
- **Chỉ số tài chính** (từ `WalletService`):
  - Tổng số ví (`ACTIVATE` vs `LOCKED`).
  - Tổng số dư toàn hệ thống (System Float = `SUM(balance)`).
  - Tổng số lượng & tổng giá trị giao dịch theo ngày/tuần/tháng, phân tách theo `type` và `status`.
  - Top ví có số dư lớn nhất / giao dịch gần nhất cần chú ý.

### FR-6: Audit Log & Thông báo (Auditability & Notification)
- **Nhật ký kiểm toán (Audit Log)**: Tự động ghi lại mọi thao tác ghi/thay đổi dữ liệu của Admin:
  - `id`, `adminUserId`, `action` (ví dụ: `USER_LOCK`, `WALLET_DEPOSIT`, `TX_REVERSE`, `ROLE_UPDATE`), `targetType` (`USER`, `WALLET`, `TRANSACTION`, `ROLE`), `targetId`, `reason`, `beforeState` (JSON), `afterState` (JSON), `ipAddress`, `createdAt`.
  - Màn hình tra cứu Audit Log (chỉ đọc, không cho phép sửa/xóa).
- **Thông báo sự kiện (tùy chọn Phase 3)**: Đẩy event lên Kafka để `NotificationService` gửi email cho user khi bị khóa/mở khóa tài khoản, khóa ví, hoặc được nạp/hoàn tiền.

---

## 3. Yêu cầu Phi chức năng (Non-Functional Requirements)

1. **Bảo mật phân tầng (Defense in Depth)**:
   - Tầng URL (`SecurityConfig`): `/api/v1/admin/**` yêu cầu `hasRole("ADMIN")`.
   - Tầng Method (`@PreAuthorize`): Kiểm tra chính xác từng quyền cụ thể (`hasAuthority('ADMIN_MANAGE_USERS')`, `hasAuthority('ADMIN_VIEW_ALL_WALLETS')`, v.v.) để sẵn sàng mở rộng các role phụ (`SUPPORT`, `AUDITOR`).
2. **Toàn vẹn dữ liệu tài chính**:
   - Sử dụng `PESSIMISTIC_WRITE` lock theo thứ tự `walletId` tăng dần khi thao tác 2 ví cùng lúc (tránh deadlock).
   - Mọi API thay đổi tiền (`deposit`, `withdraw`, `adjustment`, `reverse`) bắt buộc dùng `@Idempotent`.
   - Không xóa cứng (`DELETE`) user, ví hoặc giao dịch; chỉ dùng soft-disable (`enabled = false`) hoặc trạng thái (`LOCKED`, `REVERSED`).
3. **Tách biệt Microservice**:
   - `AuthService` chỉ thao tác `wallet_auth_db`; `WalletService` chỉ thao tác `wallet_service_db`.
   - Dữ liệu kết hợp (ví dụ: chi tiết User kèm Ví) được ghép ở Frontend (gọi song song 2 API qua Gateway) hoặc qua gRPC nếu cần phía backend.
4. **Hiệu năng & Chỉ mục Database**:
   - Bắt buộc phân trang ở mọi API danh sách.
   - Bổ sung index cho các trường lọc mới: `wallet(user_id, wallet_status)`, `transactions(status, type, created_at)`, `admin_audit_logs(admin_user_id, target_type, created_at)`.

---

## 4. Kiến trúc Triển khai Đề xuất

### 4.1. Quyết định kiến trúc
> **Khuyến nghị:** Mở rộng Admin endpoints trực tiếp trên `AuthService` và `WalletService` thay vì tạo `AdminService` riêng.
> Lý do: Hai service đã sở hữu riêng DB (`auth-db`, `wallet-db`), đã có sẵn `SecurityConfig` cho `/api/v1/admin/**` và RBAC. Nếu tách thêm `AdminService` riêng sẽ phải viết hàng loạt gRPC proxy chỉ để CRUD mà không mang lại lợi ích tương xứng ở quy mô hiện tại.

### 4.2. Sơ đồ luồng hệ thống Admin

```mermaid
flowchart LR
    AdminUI["EFE_Gui\nNext.js /admin/**"] --> GW["GatewayService (:8080)\nCORS + Path Routing"]

    GW -->|"/api/v1/admin/auth/**"| Auth["AuthService (:8083)\nUsers, Roles, Permissions\nAuth Stats & Audit"]
    GW -->|"/api/v1/admin/wallet/**"| Wallet["WalletService (:8084)\nWallets, Transactions\nDeposit/Adjust/Refund\nWallet Stats & Audit"]

    Auth --> AuthDB[("auth-db\nPostgreSQL")]
    Auth --> Redis[("Redis\nBlacklist/Session")]
    Wallet --> WalletDB[("wallet-db\nPostgreSQL")]

    Auth -.->|Kafka: admin-events| Kafka["Kafka (:9092)"]
    Wallet -.->|Kafka: admin-events| Kafka
    Kafka --> Noti["NotificationService (:8085)\nEmail Alerts"]
```

---

## 5. Chi tiết Triển khai theo từng Module

### 5.1. `GatewayService`
1. Cập nhật `GatewayService/src/main/resources/application.yaml`:
   - Route `auth-service`: thêm `/api/v1/admin/auth/**`.
   - Route `wallet-service`: thêm `/api/v1/admin/wallet/**`.
2. Cập nhật `GatewayService/.../CorsConfig.java`:
   - Bổ sung `"PATCH"` vào `setAllowedMethods`.

### 5.2. `AuthService`

#### Thay đổi Database & Repository
- Tạo `PermissionsRepository extends JpaRepository<Permissions, UUID>`.
- Nâng cấp `UserReponsitory` kế thừa thêm `JpaSpecificationExecutor<User>` để lọc/tìm kiếm động.
- Thêm entity `AdminAuditLog` (bảng `admin_audit_logs`) lưu lịch sử thao tác quản trị phía Auth.
- Cập nhật `UserProfileResponse` trả về thêm: `id`, `roles` (`Set<String>`), `permissions` (`Set<String>`), `enabled`.

#### Thiết kế API Contract (`/api/v1/admin/auth`)

| Method & Endpoint | Permission yêu cầu | Chức năng |
|---|---|---|
| `GET /api/v1/admin/auth/stats` | `ADMIN_MANAGE_USERS` | Thống kê user (tổng, active, locked, mới theo ngày) |
| `GET /api/v1/admin/auth/users` | `ADMIN_MANAGE_USERS` | Danh sách user (phân trang, `keyword`, `enabled`, `role`) |
| `GET /api/v1/admin/auth/users/{id}` | `ADMIN_MANAGE_USERS` | Chi tiết user (profile + roles + permissions) |
| `POST /api/v1/admin/auth/users` | `ADMIN_MANAGE_USERS` | Tạo tài khoản mới (có thể chỉ định role) |
| `PATCH /api/v1/admin/auth/users/{id}/status` | `ADMIN_MANAGE_USERS` | Khóa / mở khóa user (`{ enabled, reason }`) + revoke Redis token |
| `PUT /api/v1/admin/auth/users/{id}/roles` | `ADMIN_MANAGE_USERS` | Gán / cập nhật danh sách role cho user (`{ roleIds, reason }`) |
| `GET /api/v1/admin/auth/roles` | `ADMIN_MANAGE_ROLES` | Danh sách roles kèm permissions |
| `POST /api/v1/admin/auth/roles` | `ADMIN_MANAGE_ROLES` | Tạo role mới (`{ name, permissionIds }`) |
| `PUT /api/v1/admin/auth/roles/{id}` | `ADMIN_MANAGE_ROLES` | Cập nhật tên / permissions của role |
| `DELETE /api/v1/admin/auth/roles/{id}` | `ADMIN_MANAGE_ROLES` | Xóa role tùy chỉnh (chặn xóa `USER`, `ADMIN`) |
| `GET /api/v1/admin/auth/permissions` | `ADMIN_MANAGE_PERMISSIONS` | Danh sách toàn bộ permissions |
| `GET /api/v1/admin/auth/audit-logs` | `ADMIN_MANAGE_USERS` | Tra cứu nhật ký thao tác Admin phía Auth |

### 5.3. `WalletService`

#### Thay đổi Database & Repository
- Cập nhật `WalletEntity.java`:
  - Thêm `unique = true` cho `userId`, `precision = 19, scale = 4` cho `balance`.
  - Bổ sung `lockedReason` (`String`), `lockedBy` (`UUID`), `lockedAt` (`LocalDateTime`).
- Cập nhật `TransactionEntity.java`:
  - Thêm `@Builder.Default` cho `fee = BigDecimal.ZERO`, đặt mặc định `currency = "VND"`.
  - Thêm `relatedTransactionId` (`UUID`, nullable) để liên kết giao dịch `REFUND` với giao dịch gốc bị `REVERSED`.
  - Bổ sung index cho `(status)`, `(type)`, `(createdAt)`.
- Thêm entity `WalletAuditLog` (bảng `wallet_audit_logs`) lưu lịch sử thao tác tài chính của Admin.
- Nâng cấp `WalletRepository` và `TransactionRepository` kế thừa `JpaSpecificationExecutor` để lọc đa điều kiện.

#### Thiết kế API Contract (`/api/v1/admin/wallet`)

| Method & Endpoint | Permission yêu cầu | Chức năng |
|---|---|---|
| `GET /api/v1/admin/wallet/stats` | `ADMIN_VIEW_ALL_WALLETS` | Tổng số ví, tổng số dư hệ thống, thống kê giao dịch theo ngày/loại/trạng thái |
| `GET /api/v1/admin/wallet/wallets` | `ADMIN_VIEW_ALL_WALLETS` | Danh sách ví (phân trang, `walletAddress`, `userId`, `status`, `minBalance`, `maxBalance`) |
| `GET /api/v1/admin/wallet/wallets/{walletId}` | `ADMIN_VIEW_ALL_WALLETS` | Chi tiết ví |
| `GET /api/v1/admin/wallet/wallets/by-user/{userId}` | `ADMIN_VIEW_ALL_WALLETS` | Lấy thông tin ví theo `userId` (phục vụ màn chi tiết User ở FE) |
| `PATCH /api/v1/admin/wallet/wallets/{walletId}/status` | `ADMIN_VIEW_ALL_WALLETS` *(hoặc thêm `ADMIN_MANAGE_WALLETS`)* | Khóa (`LOCKED`) / mở khóa (`ACTIVATE`) ví kèm `reason` |
| `POST /api/v1/admin/wallet/wallets/{walletId}/deposit` | `DEPOSIT` + `ROLE_ADMIN` | Nạp tiền vào ví (`Idempotency-Key`, `amount`, `description`, `externalTransactionId`) |
| `POST /api/v1/admin/wallet/wallets/{walletId}/withdraw` | `WITHDRAW` + `ROLE_ADMIN` | Rút tiền từ ví (`Idempotency-Key`, `amount`, `description`) |
| `POST /api/v1/admin/wallet/wallets/{walletId}/adjust` | `ROLE_ADMIN` | Điều chỉnh số dư cộng/trừ (`Idempotency-Key`, `amount`, `direction`, `description`) |
| `GET /api/v1/admin/wallet/transactions` | `ADMIN_VIEW_ALL_TRANSACTIONS` | Danh sách toàn bộ giao dịch (phân trang, lọc `status`, `type`, `userId`, `walletAddress`, `fromDate`, `toDate`, `minAmount`, `maxAmount`) |
| `GET /api/v1/admin/wallet/transactions/{id}` | `ADMIN_VIEW_ALL_TRANSACTIONS` | Chi tiết giao dịch bất kỳ |
| `POST /api/v1/admin/wallet/transactions/{id}/reverse` | `ADMIN_VIEW_ALL_TRANSACTIONS` | Hoàn tiền / đảo giao dịch (`Idempotency-Key`, `reason`) |
| `GET /api/v1/admin/wallet/audit-logs` | `ADMIN_VIEW_ALL_TRANSACTIONS` | Tra cứu nhật ký thao tác tài chính của Admin |

> **Lưu ý:** Với các thao tác nạp/rút/điều chỉnh (`DEPOSIT`, `WITHDRAW`, `ADJUSTMENT`), nên dùng một hằng số `SYSTEM_USER_ID = 00000000-0000-0000-0000-000000000000` và `SYSTEM_WALLET = "SYSTEM"` làm đầu đối ứng (`fromUserId`/`toUserId`) để giữ nguyên ràng buộc `nullable = false` và hiển thị `direction` (`IN`/`OUT`) chính xác trong lịch sử giao dịch của người dùng.

### 5.4. `EFE_Gui` (Frontend Admin Portal)

Tận dụng sẵn Next.js 16 App Router, Tailwind v4, `shadcn`, `lucide-react`, `sonner` đang có trong `EFE_Gui`:

1. **Cập nhật Auth & API Client**:
   - Mở rộng `StoredUser` trong `EFE_Gui/lib/auth-storage.ts` để lưu thêm `id`, `roles: string[]`, `permissions: string[]`.
   - Sửa lỗi đọc `profile.data.firstName` trong `EFE_Gui/components/auth/login-screen.tsx` và gọi `getProfile()` để lấy `roles`/`permissions`.
   - Thêm file `EFE_Gui/lib/admin-services.ts` chứa toàn bộ hàm gọi `/api/v1/admin/auth/**` và `/api/v1/admin/wallet/**`.
2. **Cấu trúc Route mới cho Admin** (tách biệt với ví cá nhân ở `/`):
   ```text
   EFE_Gui/app/admin/
   ├── layout.tsx              # AdminGuard (kiểm tra ROLE_ADMIN) + Sidebar + Topbar
   ├── page.tsx                # Dashboard tổng quan (KPI cards + biểu đồ giao dịch)
   ├── users/
   │   ├── page.tsx            # Bảng danh sách user, tìm kiếm, khóa/mở khóa, gán role
   │   └── [id]/page.tsx       # Chi tiết user + thông tin ví tương ứng
   ├── wallets/
   │   └── page.tsx            # Quản lý ví, khóa/mở khóa ví, modal Nạp/Rút/Điều chỉnh tiền
   ├── transactions/
   │   └── page.tsx            # Tra cứu giao dịch toàn hệ thống, xem chi tiết, modal Hoàn tiền
   ├── roles/
   │   └── page.tsx            # Quản lý Roles & ma trận Permissions
   └── audit-logs/
       └── page.tsx            # Tra cứu lịch sử thao tác Admin
   ```
3. **Điều hướng thông minh**:
   - Khi tài khoản đăng nhập có `ROLE_ADMIN`: hiển thị nút **"Admin Portal"** ngay trên thanh header của `dashboard.tsx` (hoặc cho phép điều hướng thẳng vào `/admin`).
   - Nếu user thường truy cập `/admin/**` -> `AdminGuard` hiển thị màn 403 hoặc redirect về `/`.

---

## 6. Lộ trình Triển khai Đề xuất (Phased Roadmap)

| Phase | Mục tiêu | Công việc chính | Ước lượng |
|---|---|---|---|
| **Phase 0: Hardening & Foundation** | Khắc phục lỗi nền tảng trước khi xây Admin | Sửa `debit()` thiếu số dư, fix claim `roles`/`role`, check `isEnabled()` ở `JwtAuthFilter`, fix `logout()`, thêm `@RestControllerAdvice`, mở rộng `/me` trả `roles`/`permissions`, thêm route `/api/v1/admin/**` & `PATCH` CORS ở Gateway. | 2–3 ngày |
| **Phase 1: Core Admin Backend** | Hoàn thiện API quản trị ở `AuthService` & `WalletService` | `AdminUserController`, `AdminRoleController`, `AdminWalletController`, `AdminTransactionController`, `AdminStatsController`, `JpaSpecificationExecutor` lọc động, `AuditLog`, khóa ví/user, nạp/rút/điều chỉnh số dư có Idempotency. | 4–5 ngày |
| **Phase 2: Admin Portal UI (`EFE_Gui`)** | Xây dựng giao diện quản trị trực quan | Layout `/admin` + `AdminGuard`, Dashboard KPI, màn hình Users, Wallets (kèm modal nạp tiền/khóa ví), Transactions (lọc đa điều kiện), Roles & Permissions, Audit Logs. | 4–5 ngày |
| **Phase 3: Advanced & QA** | Hoàn thiện nghiệp vụ nâng cao & kiểm thử | Hoàn tiền/đảo giao dịch (`reverse`), Kafka `admin-events` -> `NotificationService` gửi mail, xuất CSV, viết Integration/E2E test kiểm chứng phân quyền (`USER` -> 403, `ADMIN` -> 200) và idempotency. | 2–3 ngày |
