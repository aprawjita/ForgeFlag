FROM node:22-alpine

WORKDIR /workspace
COPY package.json package-lock.json ./
COPY sdk-typescript/package.json ./sdk-typescript/package.json
COPY dashboard/package.json ./dashboard/package.json
RUN npm ci
COPY sdk-typescript ./sdk-typescript
COPY dashboard ./dashboard

EXPOSE 5173
CMD ["npm", "run", "dev", "--workspace", "dashboard"]
