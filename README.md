# MC LAN Hub

Danh sách các world Minecraft Java đang bật **Open to LAN**. Người khác mở app Android, bấm vào world là lấy được địa chỉ để vào chơi (kiểu PojavLauncher).

```
mc-lan-hub/
├── server/             # Server Node.js, không cần thư viện ngoài
├── host-agent/         # Tool chạy trên máy đang mở world (Python 3)
├── android-app/       # App Android (Kotlin)
└── .github/workflows/  # GitHub Actions: tự build APK
```

## Cách hoạt động

1. Host mở world, bật **Open to LAN**. Minecraft phát thông báo multicast `224.0.2.60:4445`.
2. `host-agent` nghe thông báo, lấy tên world + port, rồi gửi lên server mỗi 5 giây.
3. Server giữ danh sách. World nào 20 giây không có heartbeat sẽ bị xóa.
4. App Android lấy danh sách, bấm world → sao chép `IP:port` → dán vào Minecraft (Multiplayer → Add Server).

**Lưu ý:** Open to LAN chỉ thấy được trong cùng mạng. Nếu người chơi ở nhà khác nhau, cần mạng ảo như **ZeroTier** hoặc **Tailscale**, rồi chạy `host-agent` với `--address <IP ZeroTier của host>`.

## 1. Chạy server

Node.js 18+.

```bash
cd server
HOST_TOKEN=matkhau123 PORT=3000 node server.js
```

API:
- `GET /api/worlds`: danh sách world đang online
- `POST /api/announce`: host gửi heartbeat (header `X-Token`, body `{name, address, port}`)
- `POST /api/remove`: host gỡ world (header `X-Token`, body `{address, port}`)

Deploy: Render, Railway, Fly.io hoặc VPS. Ghi lại URL, ví dụ `https://mc-hub.onrender.com`. Gói miễn phí của Render sẽ "ngủ" khi không có truy cập, lần mở đầu có thể chậm vài chục giây.

## 2. Chạy host agent (máy mở world)

Không cần cài thư viện, chỉ cần Python 3.8+.

```bash
cd host-agent
python host_agent.py --server https://mc-hub.onrender.com --token matkhau123
```

Với ZeroTier/Tailscale:

```bash
python host_agent.py --server https://mc-hub.onrender.com --token matkhau123 --address 10.147.20.5
```

Khi thấy `[OK] Tên world -> IP:port` là world đã hiện trên app.

## 3. Cấu hình app

Sửa `android-app/app/src/main/java/com/mclanhub/app/Config.kt`:

```kotlin
const val SERVER_URL = "https://mc-hub.onrender.com"
```

## 4. Build APK bằng GitHub

1. Tạo repo mới trên GitHub, đẩy toàn bộ thư mục này lên (giải nén zip rồi upload, hoặc `git push`).
2. Vào tab **Actions** → workflow **Build APK** tự chạy sau mỗi lần push vào `main`.
3. Tải APK ở mục **Artifacts** (`mc-lan-hub-apk`).
4. Muốn có bản phát hành: tạo tag rồi push, APK sẽ nằm ở mục **Releases**.
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
5. Chạy tay: Actions → Build APK → **Run workflow**.

Build trên máy (tùy chọn): mở thư mục `android-app` bằng Android Studio, rồi Build → Build APK(s).

## Bảo mật

- Ai biết URL server đều xem được danh sách. Nếu muốn riêng tư, thêm xác thực cho `GET /api/worlds`.
- `HOST_TOKEN` chặn người lạ đăng world giả. Không để lộ token.
- App bật `usesCleartextTraffic` để dùng được HTTP khi test. Khi đã dùng HTTPS có thể tắt trong `AndroidManifest.xml`.

## Giới hạn

- Chỉ hỗ trợ **Minecraft Java** (Open to LAN). Bedrock dùng cơ chế khác.
- App mở game được, nhưng không tự vào world. Người chơi vẫn phải dán địa chỉ vào Minecraft.
