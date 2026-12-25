# FreeNetwork

## Upload (bisa dari HP)
1. Buat repository **Public** bernama `FreeNetwork`, centang "Add a README".
2. Add file > Upload files > pilih `FreeNetwork.zip` > Commit.
3. Tombol Code > Codespaces > Create codespace. Di terminal jalankan:

       unzip -o FreeNetwork.zip && rm FreeNetwork.zip && git add -A && git commit -m "FreeNetwork" && git push

## Ambil APK
Tab **Actions** > **Build APK** > pilih run terbaru > **Artifacts** > unduh `FreeNetwork-apk`, ekstrak, pasang (arm64 / arm).
Build pertama jauh lebih lama karena mesin sing-box dibangun dari sumber resmi; berikutnya memakai cache.

Jika sebelumnya sudah memasang versi lama dan pemasangan gagal ("paket bentrok"), hapus dulu aplikasi lama.
Setiap build memakai kunci debug baru.

## Isi daftar server
Actions > **Update Server** > Run workflow. Setelah itu berjalan tiap jam.
Jika gagal saat push: Settings > Actions > General > Workflow permissions > Read and write.

## Fitur
- VPN: OpenVPN (server VPN Gate atau impor .ovpn) dan impor WireGuard .conf; mencoba server berikutnya jika gagal
- SSH: langsung, lewat SSL/TLS (SNI), atau WebSocket/payload
- Proxy: HTTP dan SOCKS5
- DNS: UDP/TCP publik, DoH, DoT; bisa dipakai sendiri tanpa VPN
- Split tunneling, auto-reconnect, log, cek proxy, speed test

## Batasan
- SSH WebSocket: data diteruskan mentah setelah respons 101/200 (bukan frame WebSocket RFC 6455). Payload satu tahap.
- Sertifikat TLS pada mode SNI tidak diverifikasi. Isi Host Key agar server SSH terverifikasi.
- HTTP proxy dan SSH tidak membawa UDP. IPv6 diblokir saat tunnel aktif.
- Tidak ada kill switch: saat menyambung ulang, lalu lintas sesaat lewat jaringan biasa.
  Untuk mencegahnya: Setelan Android > VPN > Always-on + blokir koneksi tanpa VPN (hati-hati, internet mati bila server mati).
- Server VPN Gate dijalankan relawan. Jangan dipakai untuk data sensitif.

## Lisensi
Mesin [sing-box](https://github.com/SagerNet/sing-box) berlisensi GPL-3.0. Jika APK dibagikan, kode sumbernya wajib ikut tersedia.
