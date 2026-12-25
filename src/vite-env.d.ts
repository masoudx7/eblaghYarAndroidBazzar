/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_STORE?: 'bazaar' | 'myket';
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
