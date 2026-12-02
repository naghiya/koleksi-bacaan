package com.naghiya.koleksibacaan

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.animation.ValueAnimator
import android.view.View
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SearchView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.naghiya.koleksibacaan.databinding.ActivityMainBinding
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val adapter = BukuAdapter { buku ->
        val intent = Intent(this, BookDetailActivity::class.java)
        intent.putExtra(BookDetailActivity.EXTRA_BOOK_ID, buku.id)
        startActivity(intent)
    }
    private var listener: ListenerRegistration? = null

    private var semuaBuku: List<Buku> = emptyList()
    private var kataKunci: String = ""
    private var filterStatus: String? = null

    private var urutan: Int = 0

    private val prefs by lazy { getSharedPreferences("profil", MODE_PRIVATE) }
    private fun kunciFoto() = "foto_" + (auth.currentUser?.uid ?: "")
    private fun kunciNim() = "nim_" + (auth.currentUser?.uid ?: "")
    private fun kunciProdi() = "prodi_" + (auth.currentUser?.uid ?: "")

    private fun kunciTarget() = "target_" + (auth.currentUser?.uid ?: "")

    private val pilihFoto =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) simpanFotoProfil(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        if (prefs.contains("mode_gelap")) {
            AppCompatDelegate.setDefaultNightMode(
                if (prefs.getBoolean("mode_gelap", false)) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val user = auth.currentUser
        if (user == null) {
            keLogin()
            return
        }

        val nama = user.displayName?.takeIf { it.isNotBlank() } ?: user.email.orEmpty()
        binding.tvHalo.text = getString(R.string.halo_pengguna, nama)
        binding.tvAkunNama.text = nama
        binding.tvAkunEmail.text = user.email.orEmpty()

        binding.rvBuku.layoutManager = LinearLayoutManager(this)
        binding.rvBuku.adapter = adapter
        pasangSwipeHapus()

        muatFotoProfil()
        muatDataMahasiswa()

        val bukaGaleri = {
            pilihFoto.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
        binding.cardProfil.setOnClickListener { bukaGaleri() }
        binding.cardAkunFoto.setOnClickListener { bukaGaleri() }
        binding.btnUbahFoto.setOnClickListener { bukaGaleri() }

        binding.btnUbahNama.setOnClickListener { tampilkanDialogUbahNama() }
        binding.btnUbahData.setOnClickListener { tampilkanDialogUbahData() }
        binding.btnUrut.setOnClickListener { tampilkanDialogUrut() }
        binding.btnAturTarget.setOnClickListener { tampilkanDialogTarget() }

        val sedangGelap = (resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        binding.switchGelap.isChecked = sedangGelap
        binding.switchGelap.setOnCheckedChangeListener { _, aktif ->
            prefs.edit().putBoolean("mode_gelap", aktif).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (aktif) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        binding.fabTambah.setOnClickListener {
            startActivity(Intent(this, BookFormActivity::class.java))
        }
        binding.btnKeluar.setOnClickListener {
            auth.signOut()
            keLogin()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            tampilkanHalaman(item.itemId)
            true
        }

        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                binding.searchView.clearFocus()
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                kataKunci = newText.orEmpty().trim()
                terapkanFilter()
                return true
            }
        })

        binding.chipGroup.setOnCheckedStateChangeListener { _, ids ->
            filterStatus = when (ids.firstOrNull()) {
                R.id.chipIngin -> getString(R.string.status_ingin_dibaca)
                R.id.chipSedang -> getString(R.string.status_sedang_dibaca)
                R.id.chipSelesai -> getString(R.string.status_selesai)
                else -> null
            }
            terapkanFilter()
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        tampilkanHalaman(binding.bottomNav.selectedItemId)
    }

    override fun onStart() {
        super.onStart()
        muatBuku()
    }

    override fun onStop() {
        super.onStop()
        listener?.remove()
        listener = null
    }

    private fun tampilkanHalaman(idMenu: Int) {
        binding.layoutDaftar.visibility =
            if (idMenu == R.id.nav_koleksi) View.VISIBLE else View.GONE
        binding.layoutStatistik.visibility =
            if (idMenu == R.id.nav_statistik) View.VISIBLE else View.GONE
        binding.layoutAkun.visibility =
            if (idMenu == R.id.nav_akun) View.VISIBLE else View.GONE
    }

    // ---------- Foto profil (disimpan lokal di HP) ----------

    private fun muatFotoProfil() {
        val base64 = prefs.getString(kunciFoto(), null) ?: return
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { tampilkanFotoProfil(it) }
    }

    private fun tampilkanFotoProfil(bitmap: Bitmap) {
        for (iv in listOf(binding.ivProfil, binding.ivAkunFoto)) {
            iv.imageTintList = null
            iv.setPadding(0, 0, 0, 0)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(bitmap)
        }
    }

    private fun simpanFotoProfil(uri: Uri) {
        try {
            val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, batas) }
            var sampel = 1
            while (batas.outWidth / sampel > 1000 || batas.outHeight / sampel > 1000) sampel *= 2

            val opsi = BitmapFactory.Options().apply { inSampleSize = sampel }
            val asli = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opsi)
            } ?: throw IllegalStateException("Gambar tidak terbaca")

            val skala = 300f / maxOf(asli.width, asli.height)
            val kecil = if (skala < 1f) {
                Bitmap.createScaledBitmap(
                    asli, (asli.width * skala).toInt(), (asli.height * skala).toInt(), true
                )
            } else asli

            val keluaran = ByteArrayOutputStream()
            kecil.compress(Bitmap.CompressFormat.JPEG, 80, keluaran)
            val base64 = Base64.encodeToString(keluaran.toByteArray(), Base64.NO_WRAP)

            prefs.edit().putString(kunciFoto(), base64).apply()
            tampilkanFotoProfil(kecil)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cover_gagal, Toast.LENGTH_LONG).show()
        }
    }

    // ---------- Data buku ----------

    private fun muatBuku() {
        val uid = auth.currentUser?.uid ?: return
        binding.progressBar.visibility = View.VISIBLE
        binding.tvKosong.visibility = View.GONE

        listener = db.collection("books")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                binding.progressBar.visibility = View.GONE

                if (error != null) {
                    binding.tvKosong.text = getString(R.string.gagal_muat)
                    binding.tvKosong.visibility = View.VISIBLE
                    return@addSnapshotListener
                }

                semuaBuku = snapshot?.toObjects(Buku::class.java).orEmpty()
                    .sortedBy { it.judul.lowercase() }
                perbaruiStatistik()
                terapkanFilter()
            }
    }

    private fun animasiAngka(tv: android.widget.TextView, target: Int) {
        ValueAnimator.ofInt(0, target).apply {
            duration = 800
            addUpdateListener { tv.text = it.animatedValue.toString() }
            start()
        }
    }
    private fun perbaruiStatistik() {
        val ingin = getString(R.string.status_ingin_dibaca)
        val sedang = getString(R.string.status_sedang_dibaca)
        val selesai = getString(R.string.status_selesai)

        val total = semuaBuku.size
        val nIngin = semuaBuku.count { it.status == ingin }
        val nSedang = semuaBuku.count { it.status == sedang }
        val nSelesai = semuaBuku.count { it.status == selesai }

        // Empat kartu angka
        animasiAngka(binding.tvStatTotal, total)
        animasiAngka(binding.tvStatIngin, nIngin)
        animasiAngka(binding.tvStatSedang, nSedang)
        animasiAngka(binding.tvStatSelesai, nSelesai)

        // Progres keseluruhan (halaman terbaca dari semua halaman)
        val totalHalaman = semuaBuku.sumOf { it.jumlahHalaman }
        val terbaca = semuaBuku.sumOf { it.halamanTerbaca }
        val persen = if (totalHalaman > 0) terbaca * 100 / totalHalaman else 0
        binding.tvPersen.text = getString(R.string.persen_format, persen)
        binding.tvHalamanTotal.text =
            getString(R.string.total_halaman_format, terbaca, totalHalaman)
        binding.progressTotal.setProgressCompat(persen, true)

        // Distribusi status
        fun persenDari(n: Int) = if (total > 0) n * 100 / total else 0
        binding.tvDistIngin.text =
            getString(R.string.distribusi_format, nIngin, persenDari(nIngin))
        binding.tvDistSedang.text =
            getString(R.string.distribusi_format, nSedang, persenDari(nSedang))
        binding.tvDistSelesai.text =
            getString(R.string.distribusi_format, nSelesai, persenDari(nSelesai))
        binding.barIngin.setProgressCompat(persenDari(nIngin), true)
        binding.barSedang.setProgressCompat(persenDari(nSedang), true)
        binding.barSelesai.setProgressCompat(persenDari(nSelesai), true)

        // Rata-rata rating dan buku terfavorit
        val dinilai = semuaBuku.filter { it.rating > 0f }
        binding.tvRataRating.text = if (dinilai.isEmpty()) {
            getString(R.string.belum_ada)
        } else {
            getString(R.string.rating_format, dinilai.map { it.rating }.average().toFloat())
        }
        val favorit = semuaBuku.maxByOrNull { it.rating }
        binding.tvFavorit.text =
            if (favorit == null || favorit.rating <= 0f) getString(R.string.belum_ada)
            else favorit.judul

        perbaruiTarget(nSelesai)
        perbaruiLanjut()

        binding.donutView.setData(nIngin, nSedang, nSelesai)
        binding.tvDonatTotal.text = total.toString()
    }

    private fun terapkanFilter() {
        val hasil = semuaBuku.filter { buku ->
            val cocokStatus = filterStatus == null || buku.status == filterStatus
            val cocokKata = kataKunci.isEmpty() ||
                    buku.judul.contains(kataKunci, ignoreCase = true) ||
                    buku.penulis.contains(kataKunci, ignoreCase = true)
            cocokStatus && cocokKata
        }
        val terurut = when (urutan) {
            1 -> hasil.sortedByDescending { it.rating }
            2 -> hasil.sortedByDescending { it.jumlahHalaman }
            else -> hasil.sortedBy { it.judul.lowercase() }
        }
        adapter.submitList(terurut)

        if (hasil.isEmpty()) {
            val pesan = if (semuaBuku.isEmpty()) R.string.daftar_kosong else R.string.tidak_ditemukan
            binding.tvKosong.text = getString(pesan)
            binding.tvKosong.visibility = View.VISIBLE
        } else {
            binding.tvKosong.visibility = View.GONE
        }
    }

    // ---------- Ubah nama ----------

    private fun tampilkanDialogUbahNama() {
        val user = auth.currentUser ?: return
        val tampilan = layoutInflater.inflate(R.layout.dialog_ubah_nama, null)
        val til = tampilan.findViewById<TextInputLayout>(R.id.tilNamaBaru)
        val et = tampilan.findViewById<TextInputEditText>(R.id.etNamaBaru)
        et.setText(user.displayName.orEmpty())
        et.setSelection(et.text?.length ?: 0)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_nama_judul)
            .setView(tampilan)
            .setNegativeButton(R.string.btn_batal, null)
            .setPositiveButton(R.string.btn_simpan, null)
            .create()

        // Tombol Simpan diatur manual supaya dialog tidak menutup kalau nama kosong
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val namaBaru = et.text.toString().trim()
                til.error = null
                if (namaBaru.isEmpty()) {
                    til.error = getString(R.string.error_nama_kosong)
                } else {
                    simpanNama(user, namaBaru, dialog)
                }
            }
        }
        dialog.show()
    }

    private fun simpanNama(user: FirebaseUser, namaBaru: String, dialog: AlertDialog) {
        val tombol = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        tombol.isEnabled = false

        val profil = userProfileChangeRequest { displayName = namaBaru }
        user.updateProfile(profil)
            .addOnSuccessListener {
                dialog.dismiss()
                binding.tvHalo.text = getString(R.string.halo_pengguna, namaBaru)
                binding.tvAkunNama.text = namaBaru
                Toast.makeText(this, R.string.nama_diperbarui, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                tombol.isEnabled = true
                Toast.makeText(this, R.string.nama_gagal, Toast.LENGTH_LONG).show()
            }
    }

    // ---------- Data mahasiswa (disimpan lokal per akun) ----------

    private fun muatDataMahasiswa() {
        val kosong = getString(R.string.nim_kosong)
        binding.tvNim.text =
            prefs.getString(kunciNim(), null)?.takeIf { it.isNotBlank() } ?: kosong
        binding.tvProdi.text =
            prefs.getString(kunciProdi(), null)?.takeIf { it.isNotBlank() } ?: kosong
    }

    private fun tampilkanDialogUbahData() {
        val tampilan = layoutInflater.inflate(R.layout.dialog_ubah_data, null)
        val etNim = tampilan.findViewById<EditText>(R.id.etNim)
        val etProdi = tampilan.findViewById<EditText>(R.id.etProdi)
        etNim.setText(prefs.getString(kunciNim(), "").orEmpty())
        etProdi.setText(prefs.getString(kunciProdi(), "").orEmpty())

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_data_judul)
            .setView(tampilan)
            .setNegativeButton(R.string.btn_batal, null)
            .setPositiveButton(R.string.btn_simpan) { _, _ ->
                prefs.edit()
                    .putString(kunciNim(), etNim.text.toString().trim())
                    .putString(kunciProdi(), etProdi.text.toString().trim())
                    .apply()
                muatDataMahasiswa()
                Toast.makeText(this, R.string.data_diperbarui, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun tampilkanDialogUrut() {
        val pilihan = arrayOf(
            getString(R.string.urut_judul),
            getString(R.string.urut_rating),
            getString(R.string.urut_halaman)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_urut_judul)
            .setSingleChoiceItems(pilihan, urutan) { dialog, which ->
                urutan = which
                terapkanFilter()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.btn_batal, null)
            .show()
    }
    private fun perbaruiTarget(selesai: Int) {
        val target = prefs.getInt(kunciTarget(), 0)
        if (target <= 0) {
            binding.tvTarget.text = getString(R.string.target_belum)
            binding.progressTarget.setProgressCompat(0, true)
        } else {
            binding.tvTarget.text = getString(R.string.target_format, selesai, target)
            binding.progressTarget.setProgressCompat(minOf(selesai * 100 / target, 100), true)
        }
    }

    private fun tampilkanDialogTarget() {
        val et = EditText(this)
        et.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        et.hint = getString(R.string.hint_target)
        val sekarang = prefs.getInt(kunciTarget(), 0)
        if (sekarang > 0) et.setText(sekarang.toString())

        val pad = (20 * resources.displayMetrics.density).toInt()
        val wadah = android.widget.FrameLayout(this)
        wadah.setPadding(pad, pad / 2, pad, 0)
        wadah.addView(et)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_target_judul)
            .setView(wadah)
            .setNegativeButton(R.string.btn_batal, null)
            .setPositiveButton(R.string.btn_simpan, null)
            .create()

        // Tombol Simpan diatur manual supaya dialog tidak menutup kalau angka salah
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val angka = et.text.toString().trim().toIntOrNull()
                if (angka == null || angka !in 1..999) {
                    et.error = getString(R.string.error_target)
                } else {
                    prefs.edit().putInt(kunciTarget(), angka).apply()
                    dialog.dismiss()
                    perbaruiTarget(
                        semuaBuku.count { it.status == getString(R.string.status_selesai) }
                    )
                    Toast.makeText(this, R.string.target_tersimpan, Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }
    private fun perbaruiLanjut() {
        val sedang = getString(R.string.status_sedang_dibaca)
        val buku = semuaBuku
            .filter { it.status == sedang && it.jumlahHalaman > 0 }
            .maxByOrNull { it.halamanTerbaca * 100 / it.jumlahHalaman }

        if (buku == null) {
            binding.cardLanjut.visibility = View.GONE
            return
        }

        val persen = buku.halamanTerbaca * 100 / buku.jumlahHalaman
        binding.cardLanjut.visibility = View.VISIBLE
        binding.tvLanjutJudul.text = buku.judul
        binding.tvLanjutInfo.text = getString(
            R.string.lanjut_format, buku.halamanTerbaca, buku.jumlahHalaman, persen
        )
        binding.progressLanjut.setProgressCompat(persen, true)
        binding.cardLanjut.setOnClickListener {
            val intent = Intent(this, BookDetailActivity::class.java)
            intent.putExtra(BookDetailActivity.EXTRA_BOOK_ID, buku.id)
            startActivity(intent)
        }
    }
    private fun pasangSwipeHapus() {
        val callback = object : ItemTouchHelper.SimpleCallback(
            0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val posisi = viewHolder.bindingAdapterPosition
                val buku = adapter.currentList.getOrNull(posisi)
                if (buku == null) {
                    adapter.notifyDataSetChanged()
                    return
                }
                hapusBuku(buku)
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.rvBuku)
    }

    private fun hapusBuku(buku: Buku) {
        db.collection("books").document(buku.id).delete()
            .addOnSuccessListener {
                Snackbar.make(binding.layoutDaftar, R.string.buku_dihapus, Snackbar.LENGTH_LONG)
                    .setAction(R.string.btn_urungkan) { kembalikanBuku(buku) }
                    .show()
            }
            .addOnFailureListener {
                adapter.notifyDataSetChanged()
                Toast.makeText(this, R.string.hapus_gagal, Toast.LENGTH_LONG).show()
            }
    }

    private fun kembalikanBuku(buku: Buku) {
        db.collection("books").document(buku.id).set(buku)
            .addOnFailureListener {
                Toast.makeText(this, R.string.urungkan_gagal, Toast.LENGTH_LONG).show()
            }
    }
    private fun keLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
    }
}