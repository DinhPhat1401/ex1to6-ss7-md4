# Hệ thống Quản lý Y tế — Spring Cloud Config (Bài tập 1 – 6)

Repository chứa kho cấu hình tập trung (`medical-config-repo/`) và 4 dịch vụ Spring Boot (Gradle, Java 21):

- `medical-config-repo/`: Kho cấu hình tập trung lưu trên nhánh `main` của repository này:
  - `patient-service.properties` (cấu hình mặc định: cổng `8081`, Eureka, PostgreSQL với mật khẩu `{cipher}`, `message`, `app.welcome`, Actuator `refresh`)
  - `patient-service-dev.properties` (profile `dev`: cổng `8081`, MySQL)
  - `patient-service-prod.properties` (profile `prod`: cổng `8082`, PostgreSQL)
  - `discovery-server.properties` (Eureka Server: cổng `8761`)
  - `api-gateway.properties` (API Gateway: cổng `8080`, route `/api/v1/patients/**` -> `lb://patient-service`)
- `config-server/`: Spring Cloud Config Server (cổng `8888`), đọc cấu hình trực tiếp từ GitHub repository này (`search-paths=medical-config-repo`, `default-label=main`).
- `discovery-server/`: Eureka Discovery Server (cổng `8761`).
- `patient-service/`: Config Client + Spring Data JPA + Actuator `@RefreshScope` (`/api/v1/patients`, `/welcome`).
- `api-gateway/`: Spring Cloud Gateway (cổng `8080`).

---

## 1. Khởi động Config Server và kiểm tra `/patient-service/default`

```powershell
cd config-server
.\gradlew.bat bootRun
```

> Lưu ý trên macOS/Linux dùng `./gradlew bootRun`.

Sau khi khởi động thành công trên cổng `8888`, mở trình duyệt hoặc gọi `curl`:

```bash
curl http://localhost:8888/patient-service/default
```

Kết quả JSON mong đợi:

```json
{
  "name": "patient-service",
  "profiles": ["default"],
  "label": null,
  "version": "<commit-sha>",
  "state": "",
  "propertySources": [
    {
      "name": "https://github.com/DinhPhat1401/ex1to6-ss7-md4.git/medical-config-repo/patient-service.properties",
      "source": {
        "server.port": "8081",
        "eureka.client.service-url.defaultZone": "http://localhost:8761/eureka/",
        "message": "Chao mung den voi Patient Service tu Config Server",
        "app.welcome": "Chào mừng tới BV RikkeiEducation",
        "management.endpoints.web.exposure.include": "refresh",
        "spring.datasource.url": "jdbc:postgresql://localhost:5432/patient_db",
        "spring.datasource.username": "postgres",
        "spring.datasource.password": "123456",
        "spring.jpa.hibernate.ddl-auto": "update"
      }
    }
  ]
}
```

Kiểm tra các profile và service khác trên Config Server:
- `http://localhost:8888/patient-service/dev`
- `http://localhost:8888/patient-service/prod`
- `http://localhost:8888/discovery-server/default`
- `http://localhost:8888/api-gateway/default`

---

## 2. Thứ tự khởi chạy toàn hệ thống (Bài 6)

1. **Config Server (`8888`)**: `cd config-server && .\gradlew.bat bootRun`
2. **Discovery Server (`8761`)**: `cd discovery-server && .\gradlew.bat bootRun`
3. **Patient Service (`8081`)**: `cd patient-service && .\gradlew.bat bootRun`
   - Chạy profile `dev` (`8081` - MySQL): `.\gradlew.bat bootRun --args="--spring.profiles.active=dev"`
   - Chạy profile `prod` (`8082` - PostgreSQL): `.\gradlew.bat bootRun --args="--spring.profiles.active=prod"`
4. **API Gateway (`8080`)**: `cd api-gateway && .\gradlew.bat bootRun`

Kiểm tra:
- Eureka Dashboard: `http://localhost:8761` (`API-GATEWAY` và `PATIENT-SERVICE` trạng thái `UP`).
- Thêm mới bệnh nhân qua Gateway:
  ```bash
  curl -X POST http://localhost:8080/api/v1/patients \
    -H "Content-Type: application/json" \
    -d '{"fullName":"Nguyen Van A","phone":"0901234567","medicalHistory":"Kham tong quat"}'
  ```
- Refresh cấu hình động không cần khởi động lại (`@RefreshScope`):
  ```bash
  curl -X POST http://localhost:8081/actuator/refresh
  curl http://localhost:8081/welcome
  ```

---

## 3. Bảo mật khóa mã hóa `encrypt.key` và minh chứng `{cipher}` (Bài 5)

Trong `config-server/src/main/resources/application.properties`, khóa mã hóa **không được hardcode** mà đọc từ biến môi trường:

```properties
encrypt.key=${ENCRYPT_KEY}
```

Khi chạy `config-server`, truyền khóa bí mật từ bên ngoài repository:

```powershell
# PowerShell
$env:ENCRYPT_KEY="MEDICAL_KEY_SECRET_2026"
cd config-server
.\gradlew.bat bootRun
```

### Minh chứng mã hóa & giải mã mật khẩu PostgreSQL (`123456`)
1. Gọi API mã hóa trên Config Server:
   ```powershell
   curl.exe -X POST http://localhost:8888/encrypt -d "123456"
   # Kết quả: b83142fe3ad68436d59d9ce5d2dc51a8e0cf44a143a84f2453300898fe032a7c
   ```
2. Lưu vào `medical-config-repo/patient-service.properties` dưới dạng `{cipher}` (không lưu plaintext `123456` trên Git):
   ```properties
   spring.datasource.password={cipher}b83142fe3ad68436d59d9ce5d2dc51a8e0cf44a143a84f2453300898fe032a7c
   ```
3. Kiểm tra `GET http://localhost:8888/patient-service/default` → Config Server tự giải mã và trả về `"spring.datasource.password": "123456"` cho `patient-service` kết nối PostgreSQL thành công.

---

## 4. Minh chứng kết quả chạy thực tế

### Log `patient-service` lấy cấu hình từ Config Server và kết nối PostgreSQL
```text
INFO o.s.c.c.c.ConfigServerConfigDataLoader   : Fetching config from server at : http://localhost:8888
INFO o.s.c.c.c.ConfigServerConfigDataLoader   : Located environment: name=patient-service, profiles=[default], label=null, version=a287c6d1c24f4dd75f2c5fe3781ded6d03bafbe6, state=
INFO o.s.boot.tomcat.TomcatWebServer          : Tomcat initialized with port 8081 (http)
INFO com.zaxxer.hikari.HikariDataSource       : HikariPool-1 - Starting...
INFO com.zaxxer.hikari.pool.HikariPool        : HikariPool-1 - Added connection org.postgresql.jdbc.PgConnection
INFO org.hibernate.orm.connections.pooling    : HHH10001005: Database info:
    Database JDBC URL [jdbc:postgresql://localhost:5432/patient_db]
    Database driver: PostgreSQL JDBC Driver
    Database dialect: PostgreSQLDialect
    Database version: 18.4
INFO o.s.boot.tomcat.TomcatWebServer          : Tomcat started on port 8081 (http) with context path '/'
INFO c.e.p.PatientServiceApplication          : Started PatientServiceApplication in 4.616 seconds
```

### Log Refresh cấu hình động không cần khởi động lại (`POST /actuator/refresh`)
```text
# 1. Trước khi refresh (PID 1404)
GET http://localhost:8081/welcome
-> Chào mừng tới BV RikkeiAcademy

# 2. Cập nhật app.welcome trong medical-config-repo/patient-service.properties -> git commit
# 3. Kích hoạt refresh (cùng PID 1404, không khởi động lại)
POST http://localhost:8081/actuator/refresh
-> ["config.client.version", "app.welcome"]

INFO o.s.c.c.c.ConfigServerConfigDataLoader   : Fetching config from server at : http://localhost:8888
INFO o.s.cloud.endpoint.RefreshEndpoint       : Refreshed keys : [config.client.version, app.welcome]

# 4. Sau khi refresh (cùng PID 1404, uptime giữ nguyên)
GET http://localhost:8081/welcome
-> Chào mừng tới BV RikkeiEducation
```

### Kết quả gọi API qua API Gateway (`POST http://localhost:8080/api/v1/patients`)
```json
{
  "id": 1,
  "fullName": "Nguyen Van A",
  "phone": "0901234567",
  "medicalHistory": "Kham tong quat"
}
```

### Kết quả kiểm tra Profile `dev` & `prod` trên Config Server
- `GET http://localhost:8888/patient-service/dev` → trả về `patient-service-dev.properties` (`server.port=8081`, `jdbc:mysql://localhost:3306/patient_db`, `com.mysql.cj.jdbc.Driver`).
- `GET http://localhost:8888/patient-service/prod` → trả về `patient-service-prod.properties` (`server.port=8082`, `jdbc:postgresql://localhost:5432/patient_db`, `org.postgresql.Driver`).

### Log `patient-service` chạy Profile `prod` (cổng `8082` – PostgreSQL)
```text
INFO o.s.boot.tomcat.TomcatWebServer          : Tomcat initialized with port 8082 (http)
INFO com.zaxxer.hikari.pool.HikariPool        : HikariPool-1 - Added connection org.postgresql.jdbc.PgConnection
INFO org.hibernate.orm.connections.pooling    : Database JDBC URL [jdbc:postgresql://localhost:5432/patient_db]
INFO o.s.boot.tomcat.TomcatWebServer          : Tomcat started on port 8082 (http) with context path '/'
```

### Minh chứng Eureka Dashboard (`http://localhost:8761/eureka/apps`)
```text
API-GATEWAY     -> UP (port 8080)
PATIENT-SERVICE -> UP (port 8081)
```

### Minh chứng thử thách đổi mật khẩu PostgreSQL trên Git + Actuator `/actuator/refresh`
1. Mã hóa mật khẩu mới qua `POST http://localhost:8888/encrypt`, cập nhật `spring.datasource.password={cipher}...` trong `medical-config-repo/patient-service.properties` rồi `git add` & `git commit` (& `git push`).
2. Gọi `curl -X POST http://localhost:8081/actuator/refresh` → `patient-service` nạp lại cấu hình mới từ Config Server mà không cần khởi động lại.
