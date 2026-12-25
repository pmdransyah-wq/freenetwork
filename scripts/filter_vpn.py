import base64, csv, io, json, sys, urllib.request

URL = "https://www.vpngate.net/api/iphone/"
MIN_SPEED_MBPS, MAX_PING_MS, MAX_SERVERS = 50, 60, 20


def parse(text):
    lines = [l for l in text.splitlines() if l and not l.startswith("*")]
    if not lines:
        return []
    lines[0] = lines[0].lstrip("#")
    servers, spare = [], []
    for row in csv.DictReader(io.StringIO("\n".join(lines))):
        try:
            config = row["OpenVPN_ConfigData_Base64"]
            base64.b64decode(config, validate=True)
            speed = int(row["Speed"]) / 1_000_000
            ping = int(row["Ping"])
            if config:
                fast = speed >= MIN_SPEED_MBPS and ping <= MAX_PING_MS
                (servers if fast else spare).append({"hostname": row["HostName"], "ip": row["IP"], "country": row["CountryLong"],
                                "country_code": row["CountryShort"], "ping_ms": ping,
                                "speed_mbps": round(speed, 2), "score": int(row["Score"]),
                                "ovpn_base64": config})
        except (KeyError, ValueError, TypeError):
            continue
    servers.sort(key=lambda s: -s["score"])
    # Jika yang lolos terlalu sedikit, lengkapi dengan server tercepat lainnya
    if len(servers) < 5:
        servers += sorted(spare, key=lambda s: -s["speed_mbps"])[:10 - len(servers)]
    return servers[:MAX_SERVERS]


def main():
    req = urllib.request.Request(URL, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        servers = parse(resp.read().decode("utf-8", errors="ignore"))
    if not servers:
        sys.exit("Tidak ada server yang lolos filter; data lama dipertahankan.")
    with open("data/servers.json", "w", encoding="utf-8") as f:
        json.dump({"count": len(servers), "servers": servers}, f, ensure_ascii=False, indent=2)
    print(f"{len(servers)} server disimpan")


if __name__ == "__main__":
    main()
