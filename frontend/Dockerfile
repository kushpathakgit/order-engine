
# ==========================================
# Stage 1: Build React frontend
# ==========================================
FROM node:26-alpine AS build

WORKDIR /app

COPY package.json package-lock.json ./

RUN npm ci

COPY . .

# No VITE_API_BASE_URL is supplied here.
# The Axios client therefore uses relative API paths.
RUN npm run build


# ==========================================
# Stage 2: Nginx runtime
# ==========================================
FROM nginx:1.29-alpine

# Remove default Nginx website
RUN rm -rf /usr/share/nginx/html/*

# Copy production React build
COPY --from=build /app/dist /usr/share/nginx/html

# Install our Nginx configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
