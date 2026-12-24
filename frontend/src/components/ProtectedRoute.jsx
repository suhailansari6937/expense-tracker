import { useEffect, useState } from "react";
import { Navigate } from "react-router-dom";

// Only used for the logout timer. The server verifies the signature.
function expiresAt(token) {
  try {
    const payload = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
    const { exp } = JSON.parse(atob(payload));
    return Number.isFinite(exp) ? exp * 1000 : 0;
  } catch {
    return 0;
  }
}

function ProtectedRoute({ children }) {
  const token = localStorage.getItem("token");
  const expiry = token ? expiresAt(token) : 0;
  const [mountedAt] = useState(Date.now);

  useEffect(() => {
    if (!token) return;

    const timer = setTimeout(() => {
      if (localStorage.getItem("token") === token) {
        localStorage.removeItem("token");
        window.location.replace("/?expired=1");
      }
    }, Math.max(0, expiry - Date.now()));

    function onStorage(event) {
      if (event.key === "token" || event.key === null) window.location.reload();
    }
    window.addEventListener("storage", onStorage);
    return () => {
      clearTimeout(timer);
      window.removeEventListener("storage", onStorage);
    };
  }, [token, expiry]);

  if (!token) return <Navigate to="/" replace />;
  return expiry > mountedAt ? children : null;
}

export default ProtectedRoute;
