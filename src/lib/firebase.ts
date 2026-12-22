import { initializeApp } from "firebase/app";
import { getAnalytics, isSupported, type Analytics } from "firebase/analytics";
import { getAuth } from "firebase/auth";
import { getPerformance, type FirebasePerformance } from "firebase/performance";
import {
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
  memoryLocalCache,
} from "firebase/firestore";

const firebaseConfig = {
  apiKey: "AIzaSyC6oGg9qudi-L6umqGd9hoX-0OPvmTQHhU",
  authDomain: "dawalens.web.app",
  projectId: "medicine-d3ba2",
  storageBucket: "medicine-d3ba2.firebasestorage.app",
  messagingSenderId: "78961271210",
  appId: "1:78961271210:web:f3932e37f45259fbd28bd3",
  measurementId: "G-L0T2D56Y57",
};

const app = initializeApp(firebaseConfig);

let analyticsInstance: Analytics | null = null;
if (typeof window !== "undefined") {
  isSupported()
    .then((supported) => {
      if (supported) {
        analyticsInstance = getAnalytics(app);
      }
    })
    .catch((err) => {
      console.warn("[Firebase] Analytics is not supported in this environment:", err);
    });
}

void analyticsInstance;
export const auth = getAuth(app);

// Default web clients to in-memory Firestore cache to prevent indefinite
// unencrypted health data persistence in shared browsers. Explicitly confirmed
// trusted devices opt into persistent cache.
const isTrustedWebDevice =
  typeof window !== "undefined" && localStorage.getItem("dawa_trusted_device") === "true";

let perfInstance: FirebasePerformance | null = null;
if (typeof window !== "undefined" && import.meta.env.MODE !== "test") {
  try {
    perfInstance = getPerformance(app);
  } catch (err) {
    console.warn("[Firebase] Performance Monitoring could not be initialized:", err);
  }
}
export const perf = perfInstance;

export const db = initializeFirestore(app, {
  localCache: isTrustedWebDevice
    ? persistentLocalCache({
        tabManager: persistentMultipleTabManager(),
      })
    : memoryLocalCache(),
});
