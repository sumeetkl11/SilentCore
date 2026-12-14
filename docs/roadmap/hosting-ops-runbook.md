# PulseGuard 24/7 Production Hosting & Ops Runbook (Wave D1 / D2)

## 1. Supported Free / Low-Cost VM Targets
| Option | Spec | Notes |
| :--- | :--- | :--- |
| **Oracle Cloud Always Free** | `VM.Standard.A1.Flex` (`2 OCPU`, `12 GB RAM` ARM64) | Watch 7-day `<20%` CPU idle reclaim; JVM + Caddy + Virtual Threads run comfortably inside `-Xmx512m`. |
| **GCP `e2-micro`** | `2 vCPU` shared, `1 GB RAM` (US regions) | Create a `1 GB` Linux swapfile first; `-Xmx512m -XX:MaxMetaspaceSize=160m` leaves headroom for OS & Caddy. |
| **Paid VPS ($4–$7/mo)** | `1–2 vCPU`, `2 GB RAM` (Hetzner / DO / Vultr) | Zero idle-reclaim risk; simplest Docker experience. |

## 2. Swap Setup (Required on `1 GB` VMs like `e2-micro`)
```bash
sudo fallocate -l 1G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 3. Firewall, DNS & Deployment Steps
1. Point your API domain (`api.yourdomain.com`) `A` record to the VM public IPv4 address.
2. Allow inbound TCP `80` and `443` in your cloud security list / firewall.
3. Place `.env` (with `-pooler` `NEON_JDBC_URL`, direct `NEON_DIRECT_JDBC_URL`, Upstash `rediss://`, Aiven Kafka creds, and `PULSEGUARD_DOMAIN=api.yourdomain.com`) and `./certs/ca.pem` in the project directory.
4. Start the stack:
   ```bash
   docker compose -f compose.prod.yaml up -d --build
   ```
5. Point `frontend/vercel.json` `/api/:path*` destination to `https://api.yourdomain.com/api/:path*`, set `PULSEGUARD_COOKIE_SECURE=true` and `PULSEGUARD_CORS_ORIGIN=https://app.yourdomain.com`, then redeploy frontend on Vercel.

## 4. Phase C Public Signup Quota Cap (`D2`)
- New user signups default to `PULSEGUARD_DEFAULT_MONITOR_QUOTA` (default `25` in dev; set `PULSEGUARD_DEFAULT_MONITOR_QUOTA=5` in production `.env` for Phase C public signups).
- Regional worker identity defaults to `PULSEGUARD_PROBE_REGION=PRIMARY` (override e.g. `US_EAST`, `EU_WEST`, `AP_SOUTH` per worker node).
