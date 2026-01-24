# Build stage
FROM node:18-alpine AS build

WORKDIR /app

# Copy package files
COPY package.json ./

# Install dependencies using public npm registry
RUN npm config set registry https://registry.npmjs.org/ && \
    npm config set strict-ssl false && \
    npm install

# Copy source code
COPY . .

# Build the application
# Set API Gateway URL to Cloud Run service
RUN VITE_API_GATEWAY_URL=https://api-gateway-dev-870085762210.asia-south1.run.app VITE_ANALYTICS_API_URL=https://analytics-api-dev-870085762210.asia-south1.run.app/api/v1 npm run build

# Production stage - Use nginx for serving static files
FROM nginx:alpine

# Copy built assets from build stage
COPY --from=build /app/dist /usr/share/nginx/html

# Create simple nginx config for SPA
RUN echo 'server { \
    listen 8080; \
    root /usr/share/nginx/html; \
    index index.html; \
    location / { \
        try_files $uri $uri/ /index.html; \
    } \
}' > /etc/nginx/conf.d/default.conf

EXPOSE 8080

CMD ["nginx", "-g", "daemon off;"]
