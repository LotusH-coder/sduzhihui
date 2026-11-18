# 构建阶段：安装依赖并构建 H5
FROM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build:h5

# 运行阶段：Nginx 托管静态资源并反向代理 /api
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/build/h5 /usr/share/nginx/html
EXPOSE 80
