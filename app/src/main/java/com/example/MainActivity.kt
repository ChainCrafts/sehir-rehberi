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

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        binding.bottomNavigation.setupWithNavController(navController)
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.addPlaceFragment) {
                mainViewModel.startAddingNewPlace()
            }
            androidx.navigation.ui.NavigationUI.onNavDestinationSelected(item, navController)
        }

        // Apply bottom gesture/navigation bar insets to BottomNavigationView cleanly
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNavigation) { view, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.updatePadding(bottom = navBars.bottom)
            insets
        }

        // Toggle bottom navigation bar visibility depending on active screen
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val showBottomNav = destination.id == R.id.exploreMapFragment ||
                destination.id == R.id.savedPlacesFragment
            val visibility = if (showBottomNav) View.VISIBLE else View.GONE
            binding.bottomNavigation.visibility = visibility
            binding.bottomNavigationDivider.visibility = visibility
        }

        // If user already had an active persisted session on fresh launch, go straight to Explore
        if (savedInstanceState == null && mainViewModel.currentUser.value != null) {
            if (navController.currentDestination?.id == R.id.authFragment) {
                navController.navigate(R.id.action_auth_to_explore)
            }
        }
    }
}
