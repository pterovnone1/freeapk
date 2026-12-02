package com.mclanhub.app

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.mclanhub.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val handler = Handler(Looper.getMainLooper())
    private val adapter = WorldAdapter { showWorld(it) }

    private val autoRefresh = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, Config.REFRESH_SECONDS * 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.recycler.layoutManager = LinearLayoutManager(this)
        binding.recycler.adapter = adapter
        binding.btnRefresh.setOnClickListener { refresh() }
    }

    override fun onResume() {
        super.onResume()
        handler.post(autoRefresh)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autoRefresh)
    }

    private fun refresh() {
        binding.progress.visibility = View.VISIBLE

        Thread {
            val result = runCatching { Api.fetchWorlds() }

            runOnUiThread {
                binding.progress.visibility = View.GONE
                result
                    .onSuccess { worlds ->
                        adapter.submit(worlds)
                        binding.status.text = if (worlds.isEmpty()) {
                            "Chưa có world nào đang mở LAN"
                        } else {
                            "${worlds.size} world đang online"
                        }
                    }
                    .onFailure { e ->
                        binding.status.text = "Lỗi kết nối server: ${e.message}"
                    }
            }
        }.start()
    }

    private fun showWorld(world: World) {
        AlertDialog.Builder(this)
            .setTitle(world.name)
            .setMessage(
                "Địa chỉ server:\n${world.endpoint}\n\n" +
                "Sao chép rồi vào Minecraft → Multiplayer → Add Server → dán địa chỉ."
            )
            .setPositiveButton("Sao chép") { _, _ ->
                val cm = getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("mc-address", world.endpoint))
                Toast.makeText(this, "Đã sao chép ${world.endpoint}", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Mở game") { _, _ -> openLauncher() }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun openLauncher() {
        // Ưu tiên PojavLauncher (Java trên Android), sau đó Minecraft Bedrock
        val intent = listOf("net.kdt.pojavlaunch", "com.mojang.minecraftpe")
            .firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }

        if (intent != null) {
            startActivity(intent)
        } else {
            Toast.makeText(this, "Chưa cài PojavLauncher hoặc Minecraft", Toast.LENGTH_SHORT).show()
        }
    }
}
