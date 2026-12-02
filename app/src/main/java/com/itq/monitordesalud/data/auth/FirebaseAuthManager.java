package com.itq.monitordesalud.data.auth;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;

/**
 * Gestor de autenticación con Firebase Authentication.
 * <p>
 * Implementa el patrón Singleton para administrar las operaciones de inicio de sesión,
 * registro de nuevos usuarios y cierre de sesión. Expone un flujo {@link LiveData} reactivo
 * con el usuario activo actual.
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
public class FirebaseAuthManager {

    public interface OnAuthResultListener {
        void onSuccess(@NonNull FirebaseUser user);
        void onError(@NonNull String errorMessage);
    }

    private static volatile FirebaseAuthManager instance;
    private final FirebaseAuth firebaseAuth;
    private final MutableLiveData<FirebaseUser> currentUserLiveData = new MutableLiveData<>();

    private FirebaseAuthManager() {
        this.firebaseAuth = FirebaseAuth.getInstance();
        this.currentUserLiveData.setValue(firebaseAuth.getCurrentUser());

        this.firebaseAuth.addAuthStateListener(auth ->
                currentUserLiveData.postValue(auth.getCurrentUser())
        );
    }

    @NonNull
    public static FirebaseAuthManager getInstance() {
        if (instance == null) {
            synchronized (FirebaseAuthManager.class) {
                if (instance == null) {
                    instance = new FirebaseAuthManager();
                }
            }
        }
        return instance;
    }

    @NonNull
    public LiveData<FirebaseUser> getCurrentUserLiveData() {
        return currentUserLiveData;
    }

    @Nullable
    public FirebaseUser getCurrentUser() {
        return firebaseAuth.getCurrentUser();
    }

    @Nullable
    public String getUserId() {
        FirebaseUser user = getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    @Nullable
    public String getUserEmail() {
        FirebaseUser user = getCurrentUser();
        return user != null ? user.getEmail() : null;
    }

    public boolean isLoggedIn() {
        return getCurrentUser() != null;
    }

    /**
     * Inicia sesión con correo electrónico y contraseña.
     *
     * @param email Correo electrónico del usuario.
     * @param password Contraseña.
     * @param listener Callback con el resultado de la operación.
     */
    public void signIn(@NonNull String email, @NonNull String password, @NonNull OnAuthResultListener listener) {
        firebaseAuth.signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        listener.onSuccess(user);
                    } else {
                        listener.onError("No se pudo obtener el usuario autenticado.");
                    }
                })
                .addOnFailureListener(e -> listener.onError(parseAuthError(e)));
    }

    /**
     * Registra una nueva cuenta de usuario con correo y contraseña en Firebase Auth.
     *
     * @param email Correo electrónico.
     * @param password Contraseña deseada.
     * @param listener Callback con el resultado de la operación.
     */
    public void signUp(@NonNull String email, @NonNull String password, @NonNull OnAuthResultListener listener) {
        firebaseAuth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        listener.onSuccess(user);
                    } else {
                        listener.onError("No se pudo crear la cuenta de usuario.");
                    }
                })
                .addOnFailureListener(e -> listener.onError(parseAuthError(e)));
    }

    /**
     * Autentica con credenciales de Google utilizando un idToken obtenido de Google Sign-In.
     *
     * @param idToken Token de id de Google.
     * @param listener Callback con el resultado de la operación.
     */
    public void signInWithGoogleCredential(@NonNull String idToken, @NonNull OnAuthResultListener listener) {
        com.google.firebase.auth.AuthCredential credential =
                com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null);
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        listener.onSuccess(user);
                    } else {
                        listener.onError("No se pudo obtener el usuario autenticado.");
                    }
                })
                .addOnFailureListener(e -> listener.onError(parseAuthError(e)));
    }

    /**
     * Autentica con proveedor OAuth de GitHub en Android utilizando startActivityForSignInWithProvider.
     *
     * @param activity Actividad desde donde se lanza el flujo OAuth.
     * @param listener Callback con el resultado de la operación.
     */
    public void signInWithGitHub(@NonNull android.app.Activity activity, @NonNull OnAuthResultListener listener) {
        com.google.firebase.auth.OAuthProvider.Builder provider = com.google.firebase.auth.OAuthProvider.newBuilder("github.com");
        provider.addCustomParameter("allow_signup", "true");

        firebaseAuth.startActivityForSignInWithProvider(activity, provider.build())
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        listener.onSuccess(user);
                    } else {
                        listener.onError("No se pudo obtener el usuario autenticado con GitHub.");
                    }
                })
                .addOnFailureListener(e -> listener.onError(parseAuthError(e)));
    }

    /**
     * Convierte las excepciones de Firebase Auth en mensajes descriptivos para el usuario.
     */
    private String parseAuthError(@NonNull Exception e) {
        if (e instanceof FirebaseAuthException) {
            FirebaseAuthException authEx = (FirebaseAuthException) e;
            String errorCode = authEx.getErrorCode();
            if ("ERROR_CONFIGURATION_NOT_FOUND".equals(errorCode) || (e.getMessage() != null && e.getMessage().contains("CONFIGURATION_NOT_FOUND"))) {
                return "La autenticación por Correo/Contraseña no está habilitada en Firebase Console. Por favor activa 'Correo electrónico/Contraseña' en Firebase Console > Authentication > Sign-in method.";
            } else if ("ERROR_EMAIL_ALREADY_IN_USE".equals(errorCode)) {
                return "El correo electrónico ya está registrado.";
            } else if ("ERROR_INVALID_EMAIL".equals(errorCode)) {
                return "El formato del correo electrónico no es válido.";
            } else if ("ERROR_WEAK_PASSWORD".equals(errorCode)) {
                return "La contraseña es demasiado débil (mínimo 6 caracteres).";
            } else if ("ERROR_USER_NOT_FOUND".equals(errorCode) || "ERROR_WRONG_PASSWORD".equals(errorCode) || "ERROR_INVALID_CREDENTIAL".equals(errorCode)) {
                return "Correo o contraseña incorrectos.";
            }
        }
        if (e.getMessage() != null && e.getMessage().contains("CONFIGURATION_NOT_FOUND")) {
            return "La autenticación por Correo/Contraseña no está habilitada en Firebase Console. Por favor activa 'Correo electrónico/Contraseña' en Firebase Console > Authentication > Sign-in method.";
        }
        return e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Error en la operación de autenticación.";
    }

    /**
     * Cierra la sesión del usuario actual en Firebase Auth.
     */
    public void signOut() {
        firebaseAuth.signOut();
    }
}

