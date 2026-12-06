package dev.jagoba.skinholder

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withStarted
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import dev.jagoba.skinholder.core.AuthSessionManager
import dev.jagoba.skinholder.core.GlobalEvent
import dev.jagoba.skinholder.core.GlobalViewModel
import dev.jagoba.skinholder.core.SessionRefreshCoordinator
import dev.jagoba.skinholder.core.StartupRestoreResult
import dev.jagoba.skinholder.databinding.ActivityMainBinding
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    @Inject
    lateinit var authSessionManager: AuthSessionManager

    @Inject
    lateinit var sessionRefreshCoordinator: SessionRefreshCoordinator

    private val globalViewModel: GlobalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        var isStartupReady = false
        splashScreen.setKeepOnScreenCondition { !isStartupReady }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val navView: BottomNavigationView = binding.navView
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
        val navController = navHostFragment.navController

        navController.addOnDestinationChangedListener { _, destination, _ ->
            navView.visibility = if (destination.id == R.id.navigation_login) {
                View.GONE
            } else {
                View.VISIBLE
            }
        }

        if (authSessionManager.isLoggedIn()) {
            setupNavigation(navController, navView, R.id.navigation_home)
            isStartupReady = true
        } else {
            lifecycleScope.launch {
                val result = sessionRefreshCoordinator.restoreSession()
                lifecycle.withStarted {
                    when (result) {
                        is StartupRestoreResult.Restored -> {
                            globalViewModel.refreshSessionState()
                            setupNavigation(navController, navView, R.id.navigation_home)
                        }

                        is StartupRestoreResult.NoSession,
                        is StartupRestoreResult.InvalidSession,
                        -> {
                            setupNavigation(navController, navView, R.id.navigation_login)
                        }

                        is StartupRestoreResult.TransientError -> {
                            setupNavigation(navController, navView, R.id.navigation_login)
                            Snackbar.make(binding.container, result.message, Snackbar.LENGTH_LONG).show()
                        }
                    }
                    isStartupReady = true
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                globalViewModel.globalEvents.collect { event ->
                    when (event) {
                        is GlobalEvent.ShowError -> {
                            val snackbar = Snackbar.make(binding.container, event.message, Snackbar.LENGTH_LONG)
                            if (binding.navView.isVisible) {
                                snackbar.setAnchorView(binding.navView)
                            }
                            snackbar.show()
                        }

                        is GlobalEvent.SessionExpired -> {
                            if (isStartupReady && navController.currentDestination?.id != R.id.navigation_login) {
                                Snackbar.make(
                                    binding.container,
                                    getString(R.string.session_expired),
                                    Snackbar.LENGTH_LONG,
                                ).show()
                                navigateToLoginFresh(navController)
                            }
                        }

                        is GlobalEvent.LoggedOut -> startActivity(
                            Intent(this@MainActivity, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                        )
                    }
                }
            }
        }
    }

    private fun setupNavigation(navController: NavController, navView: BottomNavigationView, startDestination: Int) {
        val graph = navController.navInflater.inflate(R.navigation.mobile_navigation)
        graph.setStartDestination(startDestination)
        navController.setGraph(graph, null)
        if (startDestination == R.id.navigation_login &&
            (
                navController.currentDestination?.id != R.id.navigation_login ||
                    navController.previousBackStackEntry != null
                )
        ) {
            navigateToLoginFresh(navController)
        }
        navView.setupWithNavController(navController)
    }

    private fun navigateToLoginFresh(navController: NavController) {
        val freshGraph = navController.navInflater.inflate(R.navigation.mobile_navigation)
        freshGraph.setStartDestination(R.id.navigation_login)
        navController.setGraph(freshGraph, null)
    }
}
