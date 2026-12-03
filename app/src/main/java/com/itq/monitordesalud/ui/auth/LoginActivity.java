package com.itq.monitordesalud.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.auth.FirebaseUser;
import com.itq.monitordesalud.MainActivity;
import com.itq.monitordesalud.R;
import com.itq.monitordesalud.data.auth.BiometricSessionManager;
import com.itq.monitordesalud.data.auth.FirebaseAuthManager;

/**
 * Pantalla de inicio de sesión y registro de usuario.
 * <p>
 * Permite la autenticación con correo electrónico/contraseña y con Google Sign-In,
 * o la continuación en modo local sin autenticación.
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
public class LoginActivity extends AppCompatActivity {

    private EditText etEmail;
    private EditText etPassword;
    private TextView tvModeTitle;
    private MaterialButton btnSubmit;
    private MaterialButton btnToggleMode;
    private MaterialButton btnGoogleLogin;
    private MaterialButton btnGithubLogin;
    private MaterialButton btnBiometricLogin;
    private MaterialButton btnContinueGuest;
    private LinearProgressIndicator progressLogin;

    private boolean isRegisterMode = false;
    private GoogleSignInClient googleSignInClient;

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                    try {
                        GoogleSignInAccount account = task.getResult(ApiException.class);
                        if (account != null && account.getIdToken() != null) {
                            performGoogleFirebaseLogin(account.getIdToken());
                        } else {
                            showLoading(false);
                            Toast.makeText(this, "No se pudo obtener el token de Google", Toast.LENGTH_SHORT).show();
                        }
                    } catch (ApiException e) {
                        showLoading(false);
                        Toast.makeText(this, "Error de autenticación con Google: " + e.getStatusCode(), Toast.LENGTH_SHORT).show();
                    }
                } else {
                    showLoading(false);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        final long splashStartTime = System.currentTimeMillis();
        SplashScreen splashScreen = SplashScreen.installSplashScreen(this);
        splashScreen.setKeepOnScreenCondition(() -> System.currentTimeMillis() - splashStartTime < 1000L);

        super.onCreate(savedInstanceState);

        // Si ya hay un usuario autenticado, ir directamente a MainActivity
        if (FirebaseAuthManager.getInstance().isLoggedIn()) {
            navigateToMain();
            return;
        }

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_login);

        View root = findViewById(R.id.scroll_login);
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        setupGoogleSignIn();
        bindViews();
    }

    private void setupGoogleSignIn() {
        String webClientId = getString(R.string.default_web_client_id);
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(webClientId)
                .requestEmail()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);
    }

    private void bindViews() {
        etEmail = findViewById(R.id.et_login_email);
        etPassword = findViewById(R.id.et_login_password);
        tvModeTitle = findViewById(R.id.tv_mode_title);
        btnSubmit = findViewById(R.id.btn_login_submit);
        btnToggleMode = findViewById(R.id.btn_toggle_mode);
        btnGoogleLogin = findViewById(R.id.btn_google_login);
        btnGithubLogin = findViewById(R.id.btn_github_login);
        btnBiometricLogin = findViewById(R.id.btn_biometric_login);
        btnContinueGuest = findViewById(R.id.btn_continue_guest);
        progressLogin = findViewById(R.id.progress_login);

        btnSubmit.setOnClickListener(v -> performEmailAuth());
        btnToggleMode.setOnClickListener(v -> toggleAuthMode());
        btnGoogleLogin.setOnClickListener(v -> startGoogleSignIn());
        btnGithubLogin.setOnClickListener(v -> startGitHubSignIn());
        btnBiometricLogin.setOnClickListener(v -> startBiometricLogin());
        btnContinueGuest.setOnClickListener(v -> navigateToMain());
    }

    private void toggleAuthMode() {
        isRegisterMode = !isRegisterMode;
        if (isRegisterMode) {
            tvModeTitle.setText(R.string.login_titulo_registro);
            btnSubmit.setText(R.string.login_btn_registrar);
            btnToggleMode.setText(R.string.login_toggle_ir_sesion);
        } else {
            tvModeTitle.setText(R.string.login_titulo_sesion);
            btnSubmit.setText(R.string.login_btn_iniciar);
            btnToggleMode.setText(R.string.login_toggle_ir_registro);
        }
    }

    private void performEmailAuth() {
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        if (email.isEmpty() || password.length() < 6) {
            Toast.makeText(this, "Ingresa un correo válido y contraseña de mín. 6 caracteres", Toast.LENGTH_SHORT).show();
            return;
        }

        showLoading(true);

        FirebaseAuthManager.OnAuthResultListener listener = new FirebaseAuthManager.OnAuthResultListener() {
            @Override
            public void onSuccess(@NonNull FirebaseUser user) {
                showLoading(false);
                BiometricSessionManager sessionManager = new BiometricSessionManager(LoginActivity.this);
                sessionManager.saveEmailCredentials(email, password);

                Toast.makeText(LoginActivity.this,
                        isRegisterMode ? R.string.msg_cuenta_creada : R.string.msg_sesion_iniciada,
                        Toast.LENGTH_SHORT).show();
                navigateToMain();
            }

            @Override
            public void onError(@NonNull String errorMessage) {
                showLoading(false);
                Toast.makeText(LoginActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        };

        if (isRegisterMode) {
            FirebaseAuthManager.getInstance().signUp(email, password, listener);
        } else {
            FirebaseAuthManager.getInstance().signIn(email, password, listener);
        }
    }

    private void startGoogleSignIn() {
        showLoading(true);
        Intent signInIntent = googleSignInClient.getSignInIntent();
        googleSignInLauncher.launch(signInIntent);
    }

    private void startGitHubSignIn() {
        showLoading(true);
        FirebaseAuthManager.getInstance().signInWithGitHub(this, new FirebaseAuthManager.OnAuthResultListener() {
            @Override
            public void onSuccess(@NonNull FirebaseUser user) {
                showLoading(false);
                BiometricSessionManager sessionManager = new BiometricSessionManager(LoginActivity.this);
                sessionManager.saveOAuthSession(user.getEmail(), "github");

                Toast.makeText(LoginActivity.this, R.string.msg_sesion_iniciada, Toast.LENGTH_SHORT).show();
                navigateToMain();
            }

            @Override
            public void onError(@NonNull String errorMessage) {
                showLoading(false);
                Toast.makeText(LoginActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startBiometricLogin() {
        BiometricSessionManager sessionManager = new BiometricSessionManager(this);
        if (!sessionManager.hasBiometricSession()) {
            Toast.makeText(this, "Por favor inicia sesión con correo, Google o GitHub primero para habilitar la biometría.", Toast.LENGTH_LONG).show();
            return;
        }

        BiometricManager biometricManager = BiometricManager.from(this);
        switch (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.BIOMETRIC_WEAK)) {
            case BiometricManager.BIOMETRIC_SUCCESS:
                break;
            case BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE:
                Toast.makeText(this, "Este dispositivo no soporta autenticación biométrica.", Toast.LENGTH_SHORT).show();
                return;
            case BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE:
                Toast.makeText(this, "El sensor biométrico no está disponible actualmente.", Toast.LENGTH_SHORT).show();
                return;
            case BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED:
                Toast.makeText(this, "No hay huellas o rostros registrados en el dispositivo.", Toast.LENGTH_SHORT).show();
                return;
        }

        java.util.concurrent.Executor executor = ContextCompat.getMainExecutor(this);
        BiometricPrompt biometricPrompt = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                super.onAuthenticationSucceeded(result);
                if (FirebaseAuthManager.getInstance().isLoggedIn()) {
                    Toast.makeText(LoginActivity.this, R.string.msg_sesion_iniciada, Toast.LENGTH_SHORT).show();
                    navigateToMain();
                    return;
                }

                String provider = sessionManager.getSavedProvider();
                if ("google".equals(provider)) {
                    startGoogleSignIn();
                } else if ("github".equals(provider)) {
                    startGitHubSignIn();
                } else {
                    String email = sessionManager.getSavedEmail();
                    String password = sessionManager.getSavedPassword();
                    if (email != null && password != null) {
                        showLoading(true);
                        FirebaseAuthManager.getInstance().signIn(email, password, new FirebaseAuthManager.OnAuthResultListener() {
                            @Override
                            public void onSuccess(@NonNull FirebaseUser user) {
                                showLoading(false);
                                Toast.makeText(LoginActivity.this, R.string.msg_sesion_iniciada, Toast.LENGTH_SHORT).show();
                                navigateToMain();
                            }

                            @Override
                            public void onError(@NonNull String errorMessage) {
                                showLoading(false);
                                Toast.makeText(LoginActivity.this, "Error de inicio de sesión automático: " + errorMessage, Toast.LENGTH_LONG).show();
                            }
                        });
                    } else {
                        Toast.makeText(LoginActivity.this, "Por favor inicia sesión manualmente.", Toast.LENGTH_SHORT).show();
                    }
                }
            }

            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                super.onAuthenticationError(errorCode, errString);
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    Toast.makeText(LoginActivity.this, "Error biométrico: " + errString, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onAuthenticationFailed() {
                super.onAuthenticationFailed();
                Toast.makeText(LoginActivity.this, "Autenticación biométrica fallida.", Toast.LENGTH_SHORT).show();
            }
        });

        BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Autenticación Biométrica")
                .setSubtitle("Usa tu huella digital o reconocimiento facial para acceder")
                .setNegativeButtonText("Cancelar")
                .build();

        biometricPrompt.authenticate(promptInfo);
    }

    private void performGoogleFirebaseLogin(String idToken) {
        FirebaseAuthManager.getInstance().signInWithGoogleCredential(idToken, new FirebaseAuthManager.OnAuthResultListener() {
            @Override
            public void onSuccess(@NonNull FirebaseUser user) {
                showLoading(false);
                BiometricSessionManager sessionManager = new BiometricSessionManager(LoginActivity.this);
                sessionManager.saveOAuthSession(user.getEmail(), "google");

                Toast.makeText(LoginActivity.this, R.string.msg_sesion_iniciada, Toast.LENGTH_SHORT).show();
                navigateToMain();
            }

            @Override
            public void onError(@NonNull String errorMessage) {
                showLoading(false);
                Toast.makeText(LoginActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showLoading(boolean loading) {
        progressLogin.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSubmit.setEnabled(!loading);
        btnGoogleLogin.setEnabled(!loading);
        btnGithubLogin.setEnabled(!loading);
        btnBiometricLogin.setEnabled(!loading);
        btnToggleMode.setEnabled(!loading);
        btnContinueGuest.setEnabled(!loading);
    }

    private void navigateToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}
