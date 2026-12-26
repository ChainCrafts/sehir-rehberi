package com.example

import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.example.databinding.ActivityMainBinding
import com.example.viewmodel.MainViewModel

/**
 * Tek Aktiviteli (Single-Activity) mimaride tüm 5 ekranı barındıran ana aktivite.
 * Navigation Component (NavHostFragment) ve BottomNavigationView koordinasyonunu yönetir.
 * Durum verileri MainViewModel içinde tutulduğu için ekran çevirmelerinden (rotation) etkilenmez.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Tam ekran (edge-to-edge) modern Android görünümünü etkinleştirir.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // NavHostFragment üzerinden gezinme denetleyicisine (NavController) erişir.
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        // Alt gezinme çubuğunu Navigation Component ile bağlar.
        binding.bottomNavigation.setupWithNavController(navController)
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            // Kullanıcı "Mekan Ekle" sekmesine bastığında önceki düzenleme taslağı temizlenir.
            if (item.itemId == R.id.addPlaceFragment) {
                mainViewModel.startAddingNewPlace()
            }
            androidx.navigation.ui.NavigationUI.onNavDestinationSelected(item, navController)
        }

        // Sistem alt gezinme çubuğu (gesture/navigation bar) boşluğunu BottomNavigationView'e uygular.
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNavigation) { view, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.updatePadding(bottom = navBars.bottom)
            insets
        }

        // Alt gezinme çubuğunu yalnızca ana sekmelerde (Keşfet ve Profil) görünür kılar;
        // Giriş, Detay ve Mekan Ekleme ekranlarında daha ferah bir arayüz için gizler.
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val showBottomNav = destination.id == R.id.exploreMapFragment ||
                destination.id == R.id.savedPlacesFragment
            val visibility = if (showBottomNav) View.VISIBLE else View.GONE
            binding.bottomNavigation.visibility = visibility
            binding.bottomNavigationDivider.visibility = visibility
        }

        // Uygulama ilk kez açıldığında aktif bir kullanıcı oturumu kayıtlıysa
        // doğrudan Keşfet harita ekranına yönlendirir (ekran döndürmede tekrar tetiklenmez).
        if (savedInstanceState == null && mainViewModel.currentUser.value != null) {
            if (navController.currentDestination?.id == R.id.authFragment) {
                navController.navigate(R.id.action_auth_to_explore)
            }
        }
    }
}
