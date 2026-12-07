FROM node:24-alpine
WORKDIR /src
COPY packages/render/package.json packages/render/package-lock.json packages/render/
COPY packages/render/src packages/render/src
COPY apps/web apps/web
WORKDIR /src/packages/render
RUN npm ci
WORKDIR /src/apps/web
ENV NEXT_TELEMETRY_DISABLED=1
RUN npm ci && npm run build
ENV HOSTNAME=0.0.0.0
EXPOSE 3000
CMD ["npm", "run", "start"]
