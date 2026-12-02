// Importaciones modulares de Firebase Web SDK v10+
import { initializeApp } from "https://www.gstatic.com/firebasejs/10.9.0/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  signOut,
  GoogleAuthProvider,
  GithubAuthProvider,
  signInWithPopup
} from "https://www.gstatic.com/firebasejs/10.9.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  query,
  orderBy,
  limit,
  onSnapshot
} from "https://www.gstatic.com/firebasejs/10.9.0/firebase-firestore.js";

// Configuración de Firebase (Se conecta al proyecto de Firebase)
const firebaseConfig = window.FIREBASE_CONFIG || {
  apiKey: "AIzaSyCO5PJZvhzv79MXZcugrtmblbspPNUnrK8",
  authDomain: "fir-sample-d4a7d.firebaseapp.com",
  projectId: "fir-sample-d4a7d",
  storageBucket: "fir-sample-d4a7d.firebasestorage.app",
  messagingSenderId: "396045012842",
  appId: "1:396045012842:web:5c221b29d46ca1b9d6df13"
};

// Inicialización de Firebase
const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getFirestore(app);

// Referencias a elementos del DOM
const authSection = document.getElementById('auth-section');
const dashboardSection = document.getElementById('dashboard-section');
const userSection = document.getElementById('user-section');
const userEmail = document.getElementById('user-email');
const btnLogout = document.getElementById('btn-logout');

const authForm = document.getElementById('auth-form');
const authTitle = document.getElementById('auth-title');
const emailInput = document.getElementById('email');
const passwordInput = document.getElementById('password');
const btnSubmit = document.getElementById('btn-submit');
const btnGoogle = document.getElementById('btn-google');
const btnGithub = document.getElementById('btn-github');
const btnToggleMode = document.getElementById('btn-toggle-mode');
const authError = document.getElementById('auth-error');

const metricSteps = document.getElementById('metric-steps');
const metricGoalText = document.getElementById('metric-goal-text');
const progressBarFill = document.getElementById('progress-bar-fill');
const metricDistance = document.getElementById('metric-distance');
const metricCalories = document.getElementById('metric-calories');
const badgeStatus = document.getElementById('badge-status');
const historyTableBody = document.getElementById('history-table-body');

// Variables de estado local
let isRegisterMode = false;
let unsubscribeFirestore = null;
let unsubscribeUserDoc = null;
let weeklyChart = null;
let currentGoal = 10000;
let latestRecords = [];

// Función auxiliar para formatear una fecha a YYYY-MM-DD en hora local
function getLocalDateString(date = new Date()) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

// Alternar entre modo Iniciar Sesión y Registrarse
btnToggleMode.addEventListener('click', () => {
  isRegisterMode = !isRegisterMode;
  authError.classList.add('hidden');
  if (isRegisterMode) {
    authTitle.textContent = "Crear Cuenta";
    btnSubmit.textContent = "Registrarse";
    btnToggleMode.textContent = "¿Ya tienes cuenta? Inicia Sesión";
  } else {
    authTitle.textContent = "Iniciar Sesión";
    btnSubmit.textContent = "Iniciar Sesión";
    btnToggleMode.textContent = "¿No tienes cuenta? Regístrate";
  }
});

// Envio del formulario de Autenticación
authForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  authError.classList.add('hidden');
  const email = emailInput.value.trim();
  const password = passwordInput.value;

  try {
    if (isRegisterMode) {
      await createUserWithEmailAndPassword(auth, email, password);
    } else {
      await signInWithEmailAndPassword(auth, email, password);
    }
  } catch (err) {
    authError.textContent = err.message || "Error al autenticar.";
    authError.classList.remove('hidden');
  }
});

// Cierre de Sesion
btnLogout.addEventListener('click', () => {
  signOut(auth);
});

// Inicio de Sesión con Google
btnGoogle.addEventListener('click', async () => {
  authError.classList.add('hidden');
  try {
    const provider = new GoogleAuthProvider();
    await signInWithPopup(auth, provider);
  } catch (err) {
    authError.textContent = err.message || "Error al autenticar con Google.";
    authError.classList.remove('hidden');
  }
});

// Inicio de Sesión con GitHub
btnGithub.addEventListener('click', async () => {
  authError.classList.add('hidden');
  try {
    const provider = new GithubAuthProvider();
    await signInWithPopup(auth, provider);
  } catch (err) {
    authError.textContent = err.message || "Error al autenticar con GitHub.";
    authError.classList.remove('hidden');
  }
});

// Observador de Estado de Autenticación
onAuthStateChanged(auth, (user) => {
  if (user) {
    // Usuario Autenticado
    userEmail.textContent = user.email || user.uid;
    authSection.classList.add('hidden');
    dashboardSection.classList.remove('hidden');
    userSection.classList.remove('hidden');

    // Iniciar escucha en tiempo real de Firestore
    subscribeToUserSteps(user.uid);
  } else {
    // Usuario No Autenticado
    if (unsubscribeFirestore) {
      unsubscribeFirestore();
      unsubscribeFirestore = null;
    }
    if (unsubscribeUserDoc) {
      unsubscribeUserDoc();
      unsubscribeUserDoc = null;
    }
    authSection.classList.remove('hidden');
    dashboardSection.classList.add('hidden');
    userSection.classList.add('hidden');
  }
});

// Escucha en tiempo real de la subcolección de pasos y perfil del usuario
function subscribeToUserSteps(uid) {
  const userDocRef = doc(db, "users", uid);
  unsubscribeUserDoc = onSnapshot(userDocRef, (docSnap) => {
    if (docSnap.exists() && docSnap.data().dailyGoal) {
      currentGoal = docSnap.data().dailyGoal;
      renderDashboardData(latestRecords, currentGoal);
    }
  }, (error) => {
    console.error("Error al escuchar perfil de usuario:", error);
  });

  const stepsRef = collection(db, "users", uid, "registro_pasos");
  const q = query(stepsRef, orderBy("fechaId", "desc"), limit(30));

  unsubscribeFirestore = onSnapshot(q, (snapshot) => {
    const records = [];
    snapshot.forEach((doc) => {
      records.push(doc.data());
    });
    latestRecords = records;
    renderDashboardData(records, currentGoal);
  }, (error) => {
    console.error("Error al escuchar Firestore:", error);
  });
}

// Renderizado dinamico de datos en el Dashboard
function renderDashboardData(records, goal = currentGoal) {
  const todayStr = getLocalDateString();
  const todayRecord = records.find(r => r.fechaId === todayStr) || {
    pasosAcumulados: 0,
    distanciaKm: 0,
    caloriasKcal: 0,
    metaAlcanzada: false
  };

  const steps = todayRecord.pasosAcumulados || 0;
  const distance = todayRecord.distanciaKm ?? (steps * 0.75 / 1000);
  const calories = todayRecord.caloriasKcal ?? (steps * 0.04);
  const isGoalReached = steps >= goal;

  // Actualizar tarjeta principal de hoy
  metricSteps.textContent = steps.toLocaleString();
  metricGoalText.textContent = `Meta diaria: ${goal.toLocaleString()} pasos`;
  metricDistance.textContent = `${distance.toFixed(2)} km`;
  metricCalories.textContent = `${Math.round(calories)} kcal`;

  const percent = Math.min(100, Math.round((steps / goal) * 100));
  progressBarFill.style.width = `${percent}%`;

  if (isGoalReached) {
    badgeStatus.textContent = "Meta alcanzada";
    badgeStatus.className = "chip chip-reached";
    progressBarFill.style.backgroundColor = "var(--color-goal-reached)";
  } else {
    badgeStatus.textContent = "En progreso";
    badgeStatus.className = "chip chip-progress";
    progressBarFill.style.backgroundColor = "var(--color-primary)";
  }

  // Renderizar Gráfico Semanal
  renderChart(records, goal);

  // Renderizar Tabla de Historial
  renderHistoryTable(records, goal);
}

// Renderizado de Gráfica de Barras con Chart.js
function renderChart(records, goal) {
  const ctx = document.getElementById('weeklyChart').getContext('2d');
  const today = new Date();
  const labels = [];
  const dataValues = [];
  const barColors = [];

  const recordsByDate = {};
  records.forEach(r => { recordsByDate[r.fechaId] = r.pasosAcumulados || 0; });

  for (let i = 6; i >= 0; i--) {
    const d = new Date(today);
    d.setDate(d.getDate() - i);
    const dateStr = getLocalDateString(d);
    const steps = recordsByDate[dateStr] || 0;

    const labelFormatted = `${d.getDate()}/${d.getMonth() + 1}`;
    labels.push(labelFormatted);
    dataValues.push(steps);
    barColors.push(steps >= goal ? '#2E7D32' : '#00796B');
  }

  if (weeklyChart) {
    weeklyChart.destroy();
  }

  weeklyChart = new Chart(ctx, {
    type: 'bar',
    data: {
      labels: labels,
      datasets: [{
        label: 'Pasos Diarios',
        data: dataValues,
        backgroundColor: barColors,
        borderRadius: 8,
        barThickness: 28
      }]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: { display: false }
      },
      scales: {
        y: {
          beginAtZero: true,
          grid: { color: '#E0E0E0' }
        },
        x: {
          grid: { display: false }
        }
      }
    }
  });
}

// Renderizado de la Tabla de Historial
function renderHistoryTable(records, goal = currentGoal) {
  if (records.length === 0) {
    historyTableBody.innerHTML = `
      <tr>
        <td colspan="5" class="text-center text-muted">No hay registros guardados en la nube aún.</td>
      </tr>`;
    return;
  }

  let html = '';
  records.forEach(item => {
    const steps = item.pasosAcumulados || 0;
    const distance = item.distanciaKm ?? (steps * 0.75 / 1000);
    const calories = item.caloriasKcal ?? (steps * 0.04);
    const reached = item.metaAlcanzada || (steps >= goal);

    const badgeClass = reached ? 'chip chip-reached' : 'chip chip-progress';
    const badgeText = reached ? 'Meta alcanzada' : 'En progreso';
    const escapedFechaId = String(item.fechaId || '').replace(/[&<>"']/g, c => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));

    html += `
      <tr>
        <td><strong>${escapedFechaId}</strong></td>
        <td>${steps.toLocaleString()} pasos</td>
        <td>${distance.toFixed(2)} km</td>
        <td>${Math.round(calories)} kcal</td>
        <td><span class="${badgeClass}">${badgeText}</span></td>
      </tr>`;
  });

  historyTableBody.innerHTML = html;
}
