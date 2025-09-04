FROM node:20-alpine
WORKDIR /app

# copy manifest(s)
COPY package.json ./
# copy lockfile if it exists (won't fail if it doesn't)
COPY package-lock.json* ./

# prefer reproducible installs when lockfile is present
RUN if [ -f package-lock.json ]; then npm ci; else npm install; fi

# now copy source
COPY . .

RUN npm run build

EXPOSE 5173
CMD ["npm", "run", "preview", "--", "--host", "0.0.0.0", "--port", "5173"]
