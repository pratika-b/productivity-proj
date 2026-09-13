/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE_URL: string;
  // Add more VITE_ env vars here as needed
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
