# Koleksi Bacaan

Aplikasi Android untuk mencatat dan mengelola koleksi buku pribadi, lengkap dengan progres baca, rating, dan statistik. Dibuat sebagai tugas Ujian Akhir Semester (UAS) mata kuliah **Pemrograman Mobile**.

## Tampilan

<table>
  <tr>
    <td align="center"><img src="screenshots/splash.jpg" width="190" alt="Splash screen"><br><sub>Splash screen</sub></td>
    <td align="center"><img src="screenshots/login.jpg" width="190" alt="Halaman login"><br><sub>Login</sub></td>
    <td align="center"><img src="screenshots/koleksi.jpg" width="190" alt="Halaman Koleksi"><br><sub>Koleksi</sub></td>
    <td align="center"><img src="screenshots/statistik.jpg" width="190" alt="Halaman Statistik"><br><sub>Statistik</sub></td>
  </tr>
</table>

## Fitur

**Akun dan data**
- Registrasi, login, logout, dan lupa kata sandi (Firebase Authentication).
- Data buku tersimpan di Cloud Firestore dan terpisah untuk tiap pengguna.
- Daftar bersifat real-time: perubahan data langsung tampil tanpa refresh.

**Koleksi**
- Tambah, lihat, ubah, dan hapus buku (cover dari galeri, penulis, kategori, jumlah halaman, halaman terbaca, status, rating, dan tautan info).
- Pencarian berdasarkan judul atau penulis, filter status baca, dan pengurutan (judul A-Z, rating tertinggi, halaman terbanyak).
- Kartu **Lanjut membaca** untuk buku yang sedang dibaca dengan progres tertinggi.
- Geser kartu untuk menghapus, dengan tombol **Urungkan** pada Snackbar.
- Halaman detail dengan WebView untuk membuka informasi buku di dalam aplikasi.

**Statistik**
- Kartu angka (Total, Ingin Dibaca, Sedang Dibaca, Selesai) dengan animasi menghitung naik.
- Progres keseluruhan, grafik donat, distribusi status, target baca, rata-rata rating, dan buku terfavorit.

**Tampilan**
- Material Design 3 dengan tema maroon dan pink.
- Mode terang dan gelap (saklar di tab Akun, pilihan tersimpan).
- Splash screen dan ikon aplikasi adaptif.

## Teknologi

| Komponen | Teknologi |
|---|---|
| Bahasa | Kotlin |
| IDE | Android Studio |
| UI | XML, Material Design 3, ViewBinding, custom view (grafik donat) |
| Autentikasi | Firebase Authentication (Email/Password) |
| Basis data | Cloud Firestore |
| Penyimpanan lokal | SharedPreferences (foto profil, NIM, program studi, target baca, mode gelap) |
| Lainnya | WebView, photo picker, SplashScreen API, ItemTouchHelper, ValueAnimator |

## Struktur Data

Koleksi Firestore `books`, satu dokumen untuk satu buku:

| Field | Tipe | Keterangan |
|---|---|---|
| `userId` | String | UID pemilik buku |
| `judul` | String | Judul buku |
| `penulis` | String | Nama penulis |
| `kategori` | String | Kategori buku |
| `jumlahHalaman` | Number | Total halaman |
| `halamanTerbaca` | Number | Halaman yang sudah dibaca |
| `status` | String | Ingin Dibaca, Sedang Dibaca, atau Selesai |
| `rating` | Number | Nilai 0 sampai 5 |
| `linkInfo` | String | Tautan informasi buku (opsional) |
| `coverBase64` | String | Cover yang sudah dikecilkan, disimpan sebagai Base64 (opsional) |

## Aturan Keamanan Firestore

Setiap pengguna hanya dapat mengakses bukunya sendiri:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /books/{bookId} {
      allow read, delete: if request.auth != null
                          && resource.data.userId == request.auth.uid;
      allow create: if request.auth != null
                    && request.resource.data.userId == request.auth.uid;
      allow update: if request.auth != null
                    && resource.data.userId == request.auth.uid
                    && request.resource.data.userId == request.auth.uid;
    }
  }
}
```

## Cara Menjalankan

1. Clone repository ini, lalu buka di Android Studio.
2. Buat proyek Firebase di [Firebase Console](https://console.firebase.google.com), lalu daftarkan aplikasi Android dengan nama paket `com.naghiya.koleksibacaan`.
3. Unduh `google-services.json` dari Firebase dan letakkan di folder `app/`.
4. Aktifkan **Authentication** dengan metode **Email/Password**, dan buat database **Cloud Firestore**.
5. Salin aturan keamanan di atas ke tab **Rules** pada Firestore.
6. Jalankan aplikasi di emulator atau perangkat Android lewat **Run**.

## Unduh APK

APK yang sudah ditandatangani tersedia di halaman
[Releases](https://github.com/naghiya/koleksi-bacaan/releases/latest).
Setelah diunduh, izinkan instalasi dari sumber yang tidak dikenal di HP, lalu buka berkasnya. Jika Play Protect menampilkan peringatan, pilih **Pindai aplikasi** lalu lanjutkan instalasi.

## Pembuat

**Naghiya Kamila Rahmah**
NIM 240170216, Teknik Informatika
Mata kuliah Pemrograman Mobile A6, 2026
