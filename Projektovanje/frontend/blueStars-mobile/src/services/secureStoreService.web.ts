// Keep the web session in memory. Expo SecureStore is available only on native platforms.
const items = new Map<string, string>();

export const secureStoreService = {
    setItemAsync: async (key: string, value: string) => {
        items.set(key, value);
    },
    getItemAsync: async (key: string): Promise<string | null> => items.get(key) ?? null,
    deleteItemAsync: async (key: string) => {
        items.delete(key);
    },
};
