const { getDefaultConfig } = require('expo/metro-config');
const { withNativeWind } = require('nativewind/metro');

const config = getDefaultConfig(__dirname);

// Expo embeds the API URL in the manifest, so previews on different ports need separate transforms.
const apiProfile = process.env.BLUESTARS_API_PROFILE ?? 'production';
const apiUrl = process.env.BLUESTARS_API_URL ?? 'default';
config.cacheVersion = `${config.cacheVersion}-${apiProfile}-${apiUrl}`;

module.exports = withNativeWind(config, { input: './global.css' });
