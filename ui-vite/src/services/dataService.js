import apiClient, { gatewayClient } from './api';

export const analyticsService = {
  // Get daily revenue metrics
  getDailyRevenue: async (startDate, endDate) => {
    const response = await apiClient.get('/analytics/daily-revenue', {
      params: { startDate, endDate },
    });
    return response.data;
  },

  // Get order status distribution
  getOrderStatusDistribution: async (date) => {
    const response = await apiClient.get('/analytics/order-status', {
      params: { date },
    });
    return response.data;
  },

  // Get top customers
  getTopCustomers: async (limit = 10) => {
    const response = await apiClient.get('/analytics/top-customers', {
      params: { limit },
    });
    return response.data;
  },

  // Get revenue by country
  getRevenueByCountry: async (startDate, endDate) => {
    const response = await apiClient.get('/analytics/revenue-by-country', {
      params: { startDate, endDate },
    });
    return response.data;
  },

  // Get real-time metrics
  getRealTimeMetrics: async () => {
    const response = await apiClient.get('/analytics/realtime');
    return response.data;
  },

  // Get cohort analysis
  getCohortAnalysis: async (cohortMonth) => {
    const response = await apiClient.get('/analytics/cohort', {
      params: { cohortMonth },
    });
    return response.data;
  },
};

export const orderService = {
  // Get orders with pagination (from BigQuery for analytics)
  getOrders: async (page = 0, size = 20, filters = {}) => {
    const response = await apiClient.get('/orders', {
      params: { page, size, ...filters },
    });
    return response.data;
  },

  // Get single order by ID (from BigQuery)
  getOrderById: async (orderId) => {
    const response = await apiClient.get(`/orders/${orderId}`);
    return response.data;
  },
};

export const operationalService = {
  // Create new order (via API Gateway -> Reactive Services)
  createOrder: async (orderData) => {
    const response = await gatewayClient.post('/api/v1/orders', orderData);
    return response.data;
  },

  // Get order by ID from reactive service (real-time)
  getOrderByIdRealtime: async (orderId) => {
    const response = await gatewayClient.get(`/api/v1/orders/${orderId}`);
    return response.data;
  },

  // Get customer orders from reactive service (real-time)
  getCustomerOrdersRealtime: async (customerId) => {
    const response = await gatewayClient.get(`/api/v1/orders/customer/${customerId}`);
    return response.data;
  },

  // Update order status (legacy - not used with saga)
  updateOrderStatus: async (orderId, status) => {
    const response = await apiClient.patch(`/orders/${orderId}/status`, { status });
    return response.data;
  },
};

export const dataQualityService = {
  // Get data quality metrics
  getDataQualityMetrics: async (date) => {
    const response = await apiClient.get('/data-quality/metrics', {
      params: { date },
    });
    return response.data;
  },

  // Get dbt test results
  getDbtTestResults: async () => {
    const response = await apiClient.get('/data-quality/dbt-tests');
    return response.data;
  },

  // Get data freshness
  getDataFreshness: async () => {
    const response = await apiClient.get('/data-quality/freshness');
    return response.data;
  },
};

export const pipelineService = {
  // Get Airflow DAG runs
  getDagRuns: async (dagId, limit = 10) => {
    const response = await apiClient.get('/pipeline/dag-runs', {
      params: { dagId, limit },
    });
    return response.data;
  },

  // Get pipeline health
  getPipelineHealth: async () => {
    const response = await apiClient.get('/pipeline/health');
    return response.data;
  },

  // Trigger DAG
  triggerDag: async (dagId, executionDate) => {
    const response = await apiClient.post('/pipeline/trigger', {
      dagId,
      executionDate,
    });
    return response.data;
  },
};

// Combined dataService export for convenience
export const dataService = {
  ...analyticsService,
  ...orderService,
  ...dataQualityService,
  ...operationalService,
};
