# The website with Nginx, which is also the only entry to the API and to Keycloak.
# Its context is the root of the repo. The addresses arrive when it starts, so one image fits anywhere

FROM node:24.24.0-alpine@sha256:deb5d6677935319519001805859a80efb24b45a7e9e291f574809f3b938eba6f AS website
WORKDIR /sources
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM nginx:1.30.9-alpine@sha256:83cc137be6094da4a311e2882a048eb15d463ff06250f4c05dd611d27468bdce
# The image comes with a version that has a critical vulnerability, CVE-2026-4738
RUN apk add --no-cache "zlib>=1.4-r0"
COPY infra/nginx/nginx.conf /etc/nginx/nginx.conf
# When it starts, the image writes this file in /etc/nginx/conf.d with the addresses
COPY infra/nginx/website.conf.template /etc/nginx/templates/website.conf.template
RUN rm -r /etc/nginx/conf.d/* /usr/share/nginx/html/*
COPY --from=website /sources/dist/butaca-web/browser/ /usr/share/nginx/html/
# Any other variable stays as it is, because Nginx has its own with the same syntax
ENV NGINX_ENVSUBST_FILTER="^(BUTACA_|NGINX_LOCAL_RESOLVERS$)"
# The image gives the DNS of the container in NGINX_LOCAL_RESOLVERS
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1
USER nginx
EXPOSE 8080
