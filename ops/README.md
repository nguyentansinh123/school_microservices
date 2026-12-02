# Vận hành cụm dữ liệu trường học

## Khởi động trên máy phát triển

Cần Docker Compose, Java 21 và Maven. Chạy từ thư mục gốc repo. Chọn mật khẩu PostgreSQL riêng, dùng cùng giá trị khi restore. Các cổng host chỉ bind loopback.

```bash
read -rsp 'Postgres password: ' POSTGRES_PASSWORD && echo
export POSTGRES_PASSWORD
docker compose up -d
docker compose ps
docker compose exec -T coordinator psql -U postgres analytics_db < ops/init-shards.sql
ops/init-topics
```

Chờ ba database healthy và ba broker nhận kết nối trước khi init. Có thể chạy lại hai bước init. Stack dành cho dữ liệu mới. Chuyển một hệ thống đang có dữ liệu cần cửa sổ bảo trì và thử migration trên bản sao trước. Citus phân phối lại dữ liệu của bảng hiện có khi chạy create_distributed_table.

Chạy mỗi lệnh trong terminal riêng, cùng biến POSTGRES_PASSWORD. Profile `resilient` nối bốn backend vào bốn database, chọn HTTP port tương ứng route mặc định của gateway và bật Hibernate update cho môi trường phát triển. Student cần biến MAIL_USERNAME và MAIL_PASSWORD của SMTP nếu muốn gửi mail.

```bash
export SPRING_PROFILES_ACTIVE=resilient
mvn -f school-course-service/pom.xml spring-boot:run
mvn -f student-service/pom.xml spring-boot:run
mvn -f auth-service/pom.xml spring-boot:run
mvn -f analytic-service/pom.xml spring-boot:run
mvn -f api-gateway/pom.xml spring-boot:run
```

## Đường đi của một sự kiện

* Auth ghi user và pending_registration cùng transaction. Consumer student và course dùng hai group riêng để cùng nhận sự kiện, lọc role rồi tạo hồ sơ theo user ID. Khi Kafka gián đoạn, đăng ký đã commit chờ ở database.
* Student ghi pending_event cùng thay đổi đăng ký, rút môn hoặc tạo điểm danh. Khóa dòng enrollment khi rút môn tránh phát hai lần cho hai yêu cầu rút đồng thời. Relay đọc tối đa 25 dòng một lượt, khóa dòng, chờ broker xác nhận rồi xóa. Batch bị rollback khi gửi lỗi. Mỗi lần chạy tiếp theo cách lần trước một giây theo mặc định.
* Khóa Kafka là user ID hoặc course ID. Các event mới của cùng khóa đi vào cùng partition khi số partition giữ nguyên. Relay sập giữa broker ACK và DB commit có thể phát lại cả batch. Analytics lưu eventId vào processed_event trong transaction cập nhật bộ đếm. Sự kiện cũ thiếu eventId vẫn được đọc và có thể đếm lặp khi replay.
* Cụm KRaft có ba broker/controller, sáu partition mỗi topic nghiệp vụ, ba replica và min ISR bằng hai. Producer yêu cầu acks=all. Khi hai replica không còn theo kịp, việc ghi có thể dừng, outbox tiếp tục tích lũy. Ba container cùng host chia sẻ miền lỗi của host.
* Analytics retry lỗi xử lý tạm thời sau hai giây. Lỗi giải mã được gửi sang attendance-events.DLT hoặc enrollment-events.DLT, giữ partition và payload gốc. Khi xử lý bản ghi DLT, kiểm tra nguyên nhân và header nguồn, sửa dữ liệu hoặc consumer rồi gửi lại vào topic nguồn với eventId ban đầu. DLT dành cho lỗi mà handler phân loại là fatal. Lỗi nghiệp vụ retry vô hạn cần người vận hành kiểm tra lag.

## Shard và cache

Coordinator giữ auth_db, course_db, student_db và metadata analytics_db. Bảng attendance_analytics được hash theo UUID khóa chính thành 16 shard đặt trên hai worker. Khóa này tương thích khóa chính JPA hiện có. Truy vấn course/date hoặc báo cáo toàn trường có thể phải đọc nhiều shard. Mỗi shard có một placement, nên mất worker làm truy vấn liên quan thất bại cho đến khi worker trở lại hoặc được phục hồi. Coordinator cũng là điểm phụ thuộc đơn.

Dashboard GET /api/v1/analytics/dashboard trên cổng 4010 thử Redis trước, rồi đọc PostgreSQL khi cache miss hoặc Redis lỗi. Key có ngày và phiên bản schema, TTL 30 giây. Redis dùng giới hạn 96 MB và allkeys-lru. Cache tự tạo lại khi mất volume. Dữ liệu dashboard có thể trễ thêm thời gian consumer xử lý cộng với TTL. Các trường dựa trên student_analytics vẫn phụ thuộc phần tổng hợp theo sinh viên của project gốc.

## Kiểm tra khi có sự cố

```bash
docker compose exec kafka1 /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka1:29092 --describe --group analytics-group
docker compose exec kafka1 /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka1:29092 --describe --under-replicated-partitions
docker compose exec coordinator psql -U postgres student_db -c 'select topic,count(*) from pending_event group by topic'
docker compose exec coordinator psql -U postgres auth_db -c 'select count(*) from pending_registration'
docker compose exec coordinator psql -U postgres analytics_db -c "select nodename,count(*) from citus_shards where table_name='attendance_analytics'::regclass group by nodename"
docker compose exec redis redis-cli INFO stats
```

Outbox tăng khi producer chậm hoặc broker lỗi. Lag tăng trong khi outbox rỗng thường cần xem log consumer, kết nối DB hoặc thời gian truy vấn. Bảng processed_event giữ lịch sử chống trùng, dung lượng tăng theo sự kiện. Xóa lịch sử này trước khi replay có thể làm sai thống kê.

## Backup và phục hồi cụm

Dừng các JVM ghi dữ liệu trước khi backup, bao gồm relay và consumer. Chạy script từ root repo vào thư mục đích mới trên ổ đủ chỗ. Script kiểm tra sáu node đang chạy, dừng chúng, sao lưu sáu volume rồi khởi động lại. Sau khi kiểm tra cụm healthy có thể bật lại ứng dụng. Backup lạnh cần downtime theo kích thước volume.

```bash
ops/snapshot backup /path/to/new-school-snapshot
(cd /path/to/new-school-snapshot && sha256sum -c SHA256SUMS)
```

Bản sao chứa DB nghiệp vụ, outbox, metadata shard, dữ liệu hai worker, Kafka log và consumer offsets. Redis được tạo lại. Lưu bản sao và mật khẩu ở nơi phù hợp ngoài host. Backup chứa dữ liệu học sinh, cần kiểm soát quyền và mã hóa nơi lưu trữ. Script tạo file private trên host. RPO là khoảng thời gian từ bản sao tốt gần nhất. RTO phụ thuộc tốc độ đọc/ghi volume, khởi động và xác minh. Repo cung cấp lệnh backup theo yêu cầu, người vận hành chọn lịch và cửa sổ dừng dịch vụ.

Restore trên máy khác hoặc project Compose mới, cùng image/version và cùng mật khẩu. Trên cùng host cần giải phóng các cổng của stack cũ trước. Script kiểm tra checksum và toàn bộ volume đích rỗng trước khi giải nén. Nếu restore bị ngắt giữa chừng, thử lại vào project mới có volume rỗng. Giữ nguyên snapshot nguồn.

```bash
export COMPOSE_PROJECT_NAME=school-recovery
ops/snapshot restore /path/to/new-school-snapshot
docker compose ps
docker compose exec coordinator psql -U postgres analytics_db -c 'select count(*) from attendance_analytics'
docker compose exec kafka1 /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka1:29092 --describe --group analytics-group
```

Kiểm tra dữ liệu nghiệp vụ và Kafka trước khi chuyển client sang cụm phục hồi. Tránh cho hai cụm cùng nhận ghi trong thời gian chuyển đổi.

## Kết quả diễn tập

* Dừng một broker, ghi với acks=all và đọc lại snapshot-marker trên cụm hai broker.
* Gửi hai record cùng eventId. PostgreSQL ghi nhận một lượt vắng.
* Kiểm tra key dashboard trong Redis, dừng Redis và gọi lại dashboard thành công với cùng số lượt vắng.
* Restore sang volume mới. Đọc lại lượt vắng từ shard, một bản ghi chống trùng và snapshot-marker từ Kafka.
* Gửi JSON sai cú pháp vào attendance-events và đọc đúng payload từ attendance-events.DLT.
* Test outbox trong student-service mô phỏng rollback nghiệp vụ, gửi Kafka thất bại và lần retry thành công. Kiểm tra số dòng chờ tương ứng là 0, 1 và 0.
* Tắt cả ba broker rồi đăng ký tài khoản thử qua HTTP. API trả 201 và pending_registration có một dòng. Sau khi broker khởi động lại, consumer đọc đúng tài khoản và số dòng chờ về 0.
