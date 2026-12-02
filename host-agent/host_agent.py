#!/usr/bin/env python3
"""
MC LAN Hub - host agent.

Chạy trên máy đang mở world (Minecraft Java -> Open to LAN).
Lắng nghe thông báo multicast 224.0.2.60:4445 mà Minecraft phát ra,
rồi gửi tên world + địa chỉ:port lên server.

Chỉ dùng thư viện chuẩn của Python 3.8+.
"""
import argparse
import json
import re
import socket
import struct
import threading
import time
import urllib.error
import urllib.request

MCAST_GRP = "224.0.2.60"
MCAST_PORT = 4445
EXPIRE_SECONDS = 10     # không thấy thông báo trong 10 giây thì coi như world đã tắt
PATTERN = re.compile(r"\[MOTD\](.*?)\[/MOTD\]\[AD\](\d+)\[/AD\]")


def listen(found, lock, fallback_address):
    """Luồng nghe multicast. Lưu world vào dict `found`."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    if hasattr(socket, "SO_REUSEPORT"):
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEPORT, 1)
    sock.bind(("", MCAST_PORT))
    mreq = struct.pack("4sl", socket.inet_aton(MCAST_GRP), socket.INADDR_ANY)
    sock.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP, mreq)

    while True:
        data, (src_ip, _) = sock.recvfrom(1024)
        match = PATTERN.search(data.decode("utf-8", errors="ignore"))
        if not match:
            continue

        name = match.group(1).strip()[:64] or "Minecraft world"
        port = int(match.group(2))
        address = fallback_address or src_ip

        with lock:
            found[(address, port)] = {
                "name": name,
                "address": address,
                "port": port,
                "seen": time.time(),
            }


def post(server, path, token, payload):
    req = urllib.request.Request(
        server.rstrip("/") + path,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "X-Token": token},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=10) as resp:
        return resp.status


def main():
    parser = argparse.ArgumentParser(description="Gửi world Open to LAN lên MC LAN Hub.")
    parser.add_argument("--server", required=True, help="URL server, ví dụ https://mc-hub.onrender.com")
    parser.add_argument("--token", required=True, help="HOST_TOKEN của server")
    parser.add_argument("--address", default="",
                        help="IP/hostname người khác dùng để vào (ví dụ IP ZeroTier/Tailscale). "
                             "Nếu bỏ trống sẽ dùng IP LAN của máy.")
    parser.add_argument("--interval", type=float, default=5.0, help="Chu kỳ gửi heartbeat (giây)")
    args = parser.parse_args()

    found = {}
    lock = threading.Lock()
    threading.Thread(target=listen, args=(found, lock, args.address or None), daemon=True).start()

    print("Đang chờ world bật Open to LAN trong Minecraft (Java)...")
    print(f"Server: {args.server}")
    if args.address:
        print(f"Địa chỉ công bố: {args.address}")

    announced = {}  # key -> name, các world đã gửi và chưa gỡ

    try:
        while True:
            now = time.time()
            with lock:
                for key in [k for k, w in found.items() if now - w["seen"] > EXPIRE_SECONDS]:
                    del found[key]
                active = {k: dict(w) for k, w in found.items()}

            # Gỡ các world đã tắt
            for key in list(announced):
                if key not in active:
                    try:
                        post(args.server, "/api/remove", args.token,
                             {"address": key[0], "port": key[1]})
                    except Exception as exc:  # server sẽ tự xóa sau TTL
                        print(f"[CẢNH BÁO] Không gỡ được world: {exc}")
                    print(f"[-] Đã gỡ {announced.pop(key)}")

            # Gửi heartbeat cho các world đang mở
            for key, w in active.items():
                if w["address"].startswith("127."):
                    print("[CẢNH BÁO] Địa chỉ là 127.x (localhost). "
                          "Hãy chạy lại với --address <IP LAN hoặc IP ZeroTier>.")
                try:
                    post(args.server, "/api/announce", args.token, {
                        "name": w["name"],
                        "address": w["address"],
                        "port": w["port"],
                    })
                    if key not in announced:
                        print(f"[OK] {w['name']} -> {w['address']}:{w['port']}")
                    announced[key] = w["name"]
                except urllib.error.HTTPError as exc:
                    if exc.code == 401:
                        print("[LỖI] Sai --token")
                    else:
                        print(f"[LỖI] Server trả về HTTP {exc.code}")
                except Exception as exc:
                    print(f"[LỖI] Không kết nối được server: {exc}")

            time.sleep(args.interval)

    except KeyboardInterrupt:
        print("\nĐang thoát, gỡ các world khỏi danh sách...")
        for key in list(announced):
            try:
                post(args.server, "/api/remove", args.token, {"address": key[0], "port": key[1]})
            except Exception:
                pass


if __name__ == "__main__":
    main()
