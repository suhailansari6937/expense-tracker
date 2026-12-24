import axios from "axios";

const axiosInstance = axios.create({
  baseURL: import.meta.env?.VITE_API_URL,
});

axiosInstance.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem("token");

    if (token && !["/auth/login", "/users"].includes(config.url)) {
      config.headers.Authorization = `Bearer ${token}`;
    }

    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

axiosInstance.interceptors.response.use(
  (response) => response,
  (error) => {
    const token = localStorage.getItem("token");
    // Ignore late failures from an older session and public login failures.
    if (error.response?.status === 401 && token &&
        error.config?.headers?.Authorization === `Bearer ${token}`) {
      localStorage.removeItem("token");
      window.location.replace("/?expired=1");
    }
    return Promise.reject(error);
  }
);

export default axiosInstance;
