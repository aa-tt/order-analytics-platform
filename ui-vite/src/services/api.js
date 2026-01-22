import axios from 'axios';

// Analytics API (BigQuery)
const ANALYTICS_API_URL = import.meta.env.VITE_ANALYTICS_API_URL || 'http://localhost:8086/api/v1';

// API Gateway (Reactive Services)
const API_GATEWAY_URL = import.meta.env.VITE_API_GATEWAY_URL || 'http://localhost:8080';

const apiClient = axios.create({
  baseURL: ANALYTICS_API_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

const gatewayClient = axios.create({
  baseURL: API_GATEWAY_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Interceptor for request logging
apiClient.interceptors.request.use(
  (config) => {
    console.log(`API Request: ${config.method?.toUpperCase()} ${config.url}`);
    return config;
  },
  (error) => Promise.reject(error)
);

// Interceptor for response logging and error handling
apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    console.error('API Error:', error.response?.data || error.message);
    return Promise.reject(error);
  }
);

// Gateway client interceptors
gatewayClient.interceptors.request.use(
  (config) => {
    // Add correlation ID for tracing
    config.headers['X-Correlation-Id'] = `ui-${Date.now()}-${Math.random().toString(36).substr(2, 9)}`;
    // Add customer ID if available
    const customerId = localStorage.getItem('customerId') || 'guest';
    config.headers['X-Customer-Id'] = customerId;
    console.log(`Gateway Request: ${config.method?.toUpperCase()} ${config.url}`);
    return config;
  },
  (error) => Promise.reject(error)
);

gatewayClient.interceptors.response.use(
  (response) => response,
  (error) => {
    console.error('Gateway Error:', error.response?.data || error.message);
    return Promise.reject(error);
  }
);

export default apiClient;
export { gatewayClient };
