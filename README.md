# School Microservices Management System

Hệ thống quản lý trường học viết bằng Java 21, Spring Boot 3.5 và Spring Cloud Gateway. Người dùng gọi API qua gateway để quản lý tài khoản, học sinh, người giám hộ, lớp học, lịch học, đăng ký môn và điểm danh. Analytics xử lý sự kiện từ Kafka để tổng hợp báo cáo cho dashboard và từng lớp.

## Kiến trúc

| Module | Cổng HTTP | Database | Trách nhiệm |
| --- | --- | --- | --- |
| [API Gateway](api-gateway/) | 4004 | | Chuyển tiếp request, xác thực JWT cho route Student, Course và Analytics |
| [Auth Service](auth-service/) | 4000 | `auth_db` | Đăng ký, đăng nhập, refresh token, hồ sơ cá nhân, vai trò và quyền |
| [Student Service](student-service/) | 4001 | `student_db` | Hồ sơ học sinh, người giám hộ, đăng ký lớp, điểm danh và thông báo vắng học qua email |
| [School Course Service](school-course-service/) | 4003 | `course_db` | Môn học, lớp học, giảng viên và thời khóa biểu. Cung cấp gRPC trên cổng 4312 |
| [Analytics Service](analytic-service/) | 4010 | `analytics_db` | Tổng hợp dữ liệu đăng ký và điểm danh. Dùng Redis để cache dashboard |

```mermaid
flowchart LR
    Client --> Gateway["API Gateway · 4004"]
    Gateway --> Auth["Auth · 4000"]
    Gateway --> Student["Student · 4001"]
    Gateway --> Course["Course · 4003"]
    Gateway --> Analytics["Analytics · 4010"]
    Student -->|gRPC · 4312| Course
    Auth -->|Sự kiện đăng ký tài khoản| Kafka["Kafka KRaft"]
    Kafka -->|Tạo hồ sơ học sinh| Student
    Kafka -->|Tạo hồ sơ giảng viên| Course
    Student -->|Đăng ký và điểm danh| Kafka
    Kafka -->|Tổng hợp báo cáo| Analytics
    Analytics --> Redis["Redis"]
    Analytics --> Citus["PostgreSQL / Citus"]
```

Các backend sở hữu database riêng. Trong môi trường local, bốn database nằm trên cùng PostgreSQL coordinator. Bảng thống kê điểm danh của Analytics được phân phối sang hai Citus worker.

## Chạy local

Cần **Java 21**, **Maven** và **Docker Compose v2**. Chạy các lệnh từ thư mục gốc của repo.

### 1. Khởi động hạ tầng dữ liệu

```bash
read -r -s -p 'PostgreSQL password: ' POSTGRES_PASSWORD
echo
export POSTGRES_PASSWORD
docker compose up -d
docker compose ps
```

Chạy đoạn nhập mật khẩu trên trong Bash. Chờ ba PostgreSQL node báo `healthy` và các broker sẵn sàng nhận kết nối rồi khởi tạo database, shard và Kafka topic.

```bash
docker compose exec -T coordinator psql -U postgres analytics_db < ops/init-shards.sql
ops/init-topics
```

| Thành phần | Địa chỉ trên host |
| --- | --- |
| PostgreSQL coordinator | `localhost:55432` |
| Kafka bootstrap servers | `localhost:9092,localhost:9093,localhost:9094` |
| Redis | `localhost:56379` |

### 2. Chạy từng ứng dụng

Chạy mỗi lệnh Maven trong một terminal riêng. Export cùng giá trị `POSTGRES_PASSWORD` ở mỗi terminal chạy backend. Profile `resilient` cấu hình kết nối PostgreSQL, Kafka và cổng HTTP theo bảng ở trên.

```bash
SPRING_PROFILES_ACTIVE=resilient mvn -f school-course-service/pom.xml spring-boot:run
SPRING_PROFILES_ACTIVE=resilient mvn -f auth-service/pom.xml spring-boot:run
SPRING_PROFILES_ACTIVE=resilient mvn -f student-service/pom.xml spring-boot:run
SPRING_PROFILES_ACTIVE=resilient mvn -f analytic-service/pom.xml spring-boot:run
mvn -f api-gateway/pom.xml spring-boot:run
```

Student Service đọc `MAIL_USERNAME` và `MAIL_PASSWORD` từ môi trường. Dùng thông tin SMTP thật để thử gửi email. Có thể đặt thêm `MAIL_HOST` và `MAIL_PORT` nếu dùng máy chủ SMTP khác mặc định `smtp.gmail.com:587`.

Gateway mặc định kết nối tới các backend trên `localhost`. Nếu backend chạy ở địa chỉ khác, dùng `AUTH_SERVICE_URL`, `STUDENT_SERVICE_URL`, `SCHOOL_COURSE_SERVICE_URL` và `ANALYTICS_SERVICE_URL` để cấu hình lại.

### 3. Đăng ký, đăng nhập và gọi API

Ví dụ sau dành cho một database mới. Nếu đã tạo tài khoản, dùng thông tin tài khoản đó ở bước đăng nhập.

```bash
GATEWAY=http://localhost:4004

curl -fsS -X POST "$GATEWAY/auth/register" \
  -H 'Content-Type: application/json' \
  --data '{"firstName":"Demo","lastName":"User","email":"demo@example.com","password":"School1!demo","cofirmPassword":"School1!demo","phoneNumber":"+12025550123"}'

curl -fsS -X POST "$GATEWAY/auth/login" \
  -H 'Content-Type: application/json' \
  --data '{"email":"demo@example.com","password":"School1!demo"}'
```

Trường xác nhận mật khẩu trong API hiện có tên `cofirmPassword`. Sao chép giá trị `accessToken` từ phản hồi đăng nhập vào biến `TOKEN` rồi thử các request sau.

```bash
TOKEN='paste-access-token-here'

curl -fsS "$GATEWAY/users/me" -H "Authorization: Bearer $TOKEN"
curl -fsS "$GATEWAY/courses" -H "Authorization: Bearer $TOKEN"
curl -fsS "$GATEWAY/analytics/dashboard" -H "Authorization: Bearer $TOKEN"
```

Các khóa RSA đi kèm repo nằm trong thư mục `keys/local-only` và phục vụ môi trường phát triển. Auth Service ký token. Gateway xác minh token trước khi chuyển tiếp các route được bảo vệ. Auth Service xác thực các route tài khoản và kiểm tra quyền quản trị cho thao tác phân quyền và tạo tài khoản học sinh hoặc giảng viên.

## API qua Gateway

Gọi các đường dẫn bên dưới trên cổng `4004`. Dùng `Authorization: Bearer <accessToken>` cho các API nghiệp vụ. Đăng ký, đăng nhập và refresh token là các API công khai.

| Nghiệp vụ | Method và đường dẫn | Kết quả |
| --- | --- | --- |
| Tài khoản | `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh` | Đăng ký, nhận token và làm mới token |
| Hồ sơ | `GET /users/me`, `PATCH /users/me` | Xem và cập nhật hồ sơ cá nhân |
| Quyền | `GET /users/me/authorities` | Xem quyền hiệu lực của tài khoản |
| Tạo học sinh hoặc giảng viên | `POST /student/admin/register-student`, `POST /student/admin/register-teacher` | Tạo tài khoản theo vai trò với quyền `admin:write` |
| Học sinh | `GET /students?search=Nguyen&page=0&size=20`, `GET /students/{id}`, `PUT /students/{id}` | Tìm kiếm, tra cứu và cập nhật học sinh |
| Người giám hộ | `GET /students/{studentId}/guardians`, `POST /students/{studentId}/guardians` | Xem hoặc thêm người giám hộ |
| Đăng ký lớp | `POST /enrollments`, `GET /enrollments/{id}`, `GET /enrollments/students/{studentId}` | Đăng ký lớp và tra cứu hồ sơ đăng ký |
| Danh sách lớp | `GET /enrollments/courses/{courseId}?page=0&size=20` | Tra cứu đăng ký theo lớp, gồm cả đăng ký đã rút |
| Rút môn | `DELETE /enrollments/{enrollmentId}/students/{studentId}` | Chuyển đăng ký sang trạng thái `WITHDRAWN` |
| Điểm danh | `POST /attendance`, `GET /attendance/{recordId}`, `PUT /attendance/{recordId}`, `DELETE /attendance/{recordId}` | Quản lý bản ghi điểm danh |
| Điểm danh theo buổi | `GET /attendance/courses/{courseId}/date/{date}` | Xem điểm danh theo lớp và ngày |
| Lớp học | `GET /courses`, `POST /courses`, `GET /courses/{id}`, `PUT /courses/{id}`, `DELETE /courses/{id}` | Quản lý lớp. Danh sách hỗ trợ lọc theo môn, giảng viên, năm học và học kỳ |
| Môn học | `GET /subjects`, `POST /subjects`, `GET /subjects/{id}`, `PUT /subjects/{id}`, `DELETE /subjects/{id}` | Quản lý tên môn và khoa phụ trách |
| Giảng viên | `GET /teachers`, `PUT /teachers/{id}` | Tra cứu danh sách và cập nhật hồ sơ giảng viên |
| Lịch học | `GET /courses/{courseId}/schedules`, `GET /schedules/{id}`, `GET /schedules?day=MONDAY` | Xem lịch theo lớp, theo buổi hoặc theo thứ |
| Xếp lịch | `POST /courses/{courseId}/schedules`, `PUT /schedules/{id}`, `DELETE /schedules/{id}` | Thêm, sửa hoặc xóa buổi học |
| Dashboard | `GET /analytics/dashboard` | Xem tổng hợp đăng ký, lượt vắng hôm nay và xu hướng điểm danh |
| Báo cáo theo học kỳ | `GET /analytics/enrollments?academicYear=2026-2027&semester=1` | Xem thống kê đăng ký theo năm học và học kỳ |
| Báo cáo theo lớp | `GET /analytics/courses/{courseId}/enrollments`, `GET /analytics/courses/{courseId}/attendance?startDate=2026-01-01&endDate=2026-01-31` | Xem thống kê đăng ký và điểm danh của lớp |

ID nghiệp vụ dùng UUID. Ngày dùng định dạng `YYYY-MM-DD`. Khoảng ngày của báo cáo điểm danh tính cả hai đầu mút. API trả `400` nếu ngày kết thúc đứng trước ngày bắt đầu. Ví dụ request nằm trong [api-request](api-request/). Bốn backend có tài liệu OpenAPI tại `/v3/api-docs` trên cổng HTTP riêng.

## Luồng dữ liệu và khả năng phục hồi

1. **Đăng ký tài khoản.** Auth Service lưu tài khoản và sự kiện vào cùng một transaction PostgreSQL. Relay gửi sự kiện lên Kafka sau khi transaction commit. Student Service và Course Service dùng consumer group riêng để nhận cùng sự kiện rồi tạo hồ sơ theo vai trò.
2. **Đăng ký lớp.** Student Service gọi Course Service qua gRPC để đọc thông tin lớp và sức chứa. Sau đó service lưu đăng ký và outbox trong cùng một transaction. Tạo điểm danh và rút môn cũng ghi sự kiện vào outbox của Student Service.
3. **Cập nhật báo cáo.** Analytics Service đọc `enrollment-events` và `attendance-events`. Consumer lưu `eventId` cùng transaction cập nhật báo cáo để giảm nguy cơ đếm lặp khi relay gửi lại. Lỗi giải mã được lưu vào topic có hậu tố `.DLT`. Báo cáo cập nhật sau khi consumer xử lý sự kiện.
4. **Đọc dashboard.** Analytics Service cache kết quả trong Redis tối đa 30 giây. Khi cache miss hoặc Redis lỗi, service đọc lại PostgreSQL. Cache có thể tự dựng lại từ dữ liệu gốc.

Kafka dùng ba broker KRaft với replication factor 3, `min.insync.replicas=2` và producer `acks=all`. Cấu hình này cho phép ghi khi một broker ngừng và hai replica còn đồng bộ. Nếu Kafka ngừng ghi, các sự kiện đã commit tích lũy trong outbox và relay thử lại.

Citus chia bảng `attendance_analytics` thành 16 shard trên hai worker. Mỗi shard có một placement. Nếu worker mất kết nối, truy vấn cần shard trên worker đó có thể thất bại cho đến khi worker hoạt động lại hoặc được phục hồi. Toàn bộ Compose stack local chạy trên cùng một host.

## Backup, restore và xử lý sự cố

[Runbook vận hành](ops/README.md) có các lệnh kiểm tra consumer lag, outbox, phân bố shard và quy trình phục hồi. Script snapshot hỗ trợ backup lạnh. Dừng các ứng dụng ghi dữ liệu trước khi backup. Script dừng sáu node PostgreSQL và Kafka, lưu volume kèm checksum rồi khởi động lại chúng.

```bash
ops/snapshot backup /path/to/new-school-snapshot
```

Bản sao gồm PostgreSQL, dữ liệu shard, Kafka log và consumer offsets. Khi phục hồi, dùng project Compose với volume trống, cùng phiên bản image và mật khẩu PostgreSQL. Redis dựng lại cache từ PostgreSQL. Xem [quy trình restore và xác minh dữ liệu](ops/README.md#backup-và-phục-hồi-cụm) trước khi chạy trên một cụm mới.

## Kiểm thử

Chạy test từng module từ thư mục gốc.

```bash
for module in auth-service student-service school-course-service analytic-service api-gateway; do
  mvn -f "$module/pom.xml" test || break
done
```

Bộ test có kiểm tra khởi tạo Spring context, logic tài khoản, rollback và retry của outbox và HTTP route qua MockMvc. Runbook ghi lại các tình huống đã diễn tập trên Docker, gồm mất broker, Redis ngừng, bản tin lỗi và phục hồi từ bản sao.

## Tác giả

Nguyễn Tấn Sinh. [GitHub @nguyentansinh123](https://github.com/nguyentansinh123)
