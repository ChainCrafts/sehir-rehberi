package com.example.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.R
import com.example.data.AuthFailureReason
import com.example.databinding.FragmentAuthBinding
import com.example.viewmodel.MainViewModel
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch

/**
 * Ekran 1 — Giriş / Kayıt Ekranı (AuthScreen).
 *
 * Kullanıcıların kullanıcı adı ve şifre ile giriş yapabilmesini, yeni hesap oluşturabilmesini
 * veya tek dokunuşla hazır demo hesabıyla (demo / 1234) uygulamayı test edebilmesini sağlar.
 * Yatay ekran için özel `layout-land/fragment_auth.xml` düzeni kullanır ve form alanlarını
 * `onSaveInstanceState` ile ekran çevirmelerinde korur.
 */
class AuthFragment : Fragment() {

    private var _binding: FragmentAuthBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MainViewModel by activityViewModels()

    private var isRegisterMode = false
    private var isSubmitting = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAuthBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        applyInsets()
        setupTabs(savedInstanceState)
        setupInputs(savedInstanceState)
        setupButtons()
    }

    /** Üst durum çubuğu ve alt sistem gezinme çubuğu boşluklarını kenardan kenara düzen için uygular. */
    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.authScrollRoot) { root, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            root.updatePadding(bottom = systemBars.bottom)
            binding.heroTextContainer.updatePadding(top = systemBars.top + 16)
            insets
        }
    }

    /** "Giriş Yap" ve "Kayıt Ol" sekmelerini kurar; ekran döndürüldüğünde seçili sekmeyi geri yükler. */
    private fun setupTabs(savedInstanceState: Bundle?) {
        val restoredTab = savedInstanceState?.getInt(KEY_AUTH_TAB, viewModel.authSelectedTabIndex)
            ?: viewModel.authSelectedTabIndex

        binding.tabAuthMode.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                viewModel.authSelectedTabIndex = tab.position
                updateModeUi(register = tab.position == 1)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        binding.tabAuthMode.getTabAt(restoredTab)?.select()
        updateModeUi(register = restoredTab == 1)
    }

    /** Kayıt modunda isteğe bağlı "Ad Soyad" alanını gösterir ve buton metnini günceller. */
    private fun updateModeUi(register: Boolean) {
        isRegisterMode = register
        binding.tilFullname.visibility = if (register) View.VISIBLE else View.GONE
        binding.btnAuthSubmit.setText(
            if (register) R.string.auth_register_button else R.string.auth_login_button
        )
        clearFieldErrors()
    }

    /** Ekran çevirmelerinde yazılan form metinlerini geri yükler ve yazarken hata mesajlarını temizler. */
    private fun setupInputs(savedInstanceState: Bundle?) {
        savedInstanceState?.let {
            binding.etUsername.setText(it.getString(KEY_USERNAME, ""))
            binding.etPassword.setText(it.getString(KEY_PASSWORD, ""))
            binding.etFullname.setText(it.getString(KEY_FULLNAME, ""))
        }

        binding.etUsername.doAfterTextChanged { binding.tilUsername.error = null }
        binding.etPassword.doAfterTextChanged { binding.tilPassword.error = null }
    }

    /** Ana giriş/kayıt düğmesi ile Hızlı Demo Giriş düğmesinin tıklama olaylarını bağlar. */
    private fun setupButtons() {
        binding.btnAuthSubmit.setOnClickListener {
            submitAuthForm()
        }

        binding.btnDemoLogin.setOnClickListener {
            if (isSubmitting) return@setOnClickListener
            setLoadingState(true)
            viewLifecycleOwner.lifecycleScope.launch {
                val outcome = viewModel.loginAsync("demo", "1234")
                if (!isAdded || _binding == null) return@launch
                setLoadingState(false)
                val user = outcome.user
                if (user != null) {
                    Snackbar.make(
                        binding.root,
                        getString(R.string.auth_welcome_snackbar, user.fullName),
                        Snackbar.LENGTH_SHORT
                    ).show()
                    findNavController().navigate(R.id.action_auth_to_explore)
                } else {
                    Snackbar.make(
                        binding.root,
                        R.string.auth_error_invalid_credentials,
                        Snackbar.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    /** Ağ isteği sürerken çift tıklamayı önlemek için butonları geçici olarak devre dışı bırakır. */
    private fun setLoadingState(loading: Boolean) {
        isSubmitting = loading
        binding.btnAuthSubmit.isEnabled = !loading
        binding.btnDemoLogin.isEnabled = !loading
    }

    /** Form alanlarını doğrular ve seçili moda göre Firebase + yerel giriş/kayıt işlemini yürütür. */
    private fun submitAuthForm() {
        if (isSubmitting) return
        clearFieldErrors()
        val username = binding.etUsername.text?.toString()?.trim().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        val fullName = binding.etFullname.text?.toString()?.trim().orEmpty()

        var valid = true
        if (username.isBlank()) {
            binding.tilUsername.error = getString(R.string.auth_error_empty_username)
            valid = false
        } else if (isRegisterMode && username.length < 3) {
            binding.tilUsername.error = getString(R.string.auth_error_short_username)
            valid = false
        }

        if (password.isBlank()) {
            binding.tilPassword.error = getString(R.string.auth_error_empty_password)
            valid = false
        } else if (password.length < 4) {
            binding.tilPassword.error = getString(R.string.auth_error_short_password)
            valid = false
        }

        if (!valid) return

        setLoadingState(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val outcome = if (isRegisterMode) {
                viewModel.registerAsync(username, password, fullName)
            } else {
                viewModel.loginAsync(username, password)
            }

            if (!isAdded || _binding == null) return@launch
            setLoadingState(false)

            val authenticatedUser = outcome.user
            if (authenticatedUser == null) {
                when (outcome.failureReason) {
                    AuthFailureReason.USERNAME_TAKEN -> {
                        binding.tilUsername.error = getString(R.string.auth_error_username_taken)
                    }
                    else -> {
                        binding.tilPassword.error = getString(R.string.auth_error_invalid_credentials)
                    }
                }
                return@launch
            }

            Snackbar.make(
                binding.root,
                getString(R.string.auth_welcome_snackbar, authenticatedUser.fullName),
                Snackbar.LENGTH_SHORT
            ).show()
            findNavController().navigate(R.id.action_auth_to_explore)
        }
    }

    private fun clearFieldErrors() {
        binding.tilUsername.error = null
        binding.tilPassword.error = null
        binding.tilFullname.error = null
    }

    /** Ekran çevrilmeden önce aktif sekme ve girilen form verilerini Bundle içine kaydeder. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        _binding?.let { b ->
            outState.putInt(KEY_AUTH_TAB, b.tabAuthMode.selectedTabPosition)
            outState.putString(KEY_USERNAME, b.etUsername.text?.toString().orEmpty())
            outState.putString(KEY_PASSWORD, b.etPassword.text?.toString().orEmpty())
            outState.putString(KEY_FULLNAME, b.etFullname.text?.toString().orEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val KEY_AUTH_TAB = "auth_tab"
        private const val KEY_USERNAME = "auth_username"
        private const val KEY_PASSWORD = "auth_password"
        private const val KEY_FULLNAME = "auth_fullname"
    }
}
