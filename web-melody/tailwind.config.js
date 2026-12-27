/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        melody: {
          black: '#000000',
          canvas: '#0E0E10',
          surface: '#18181C',
          elevated: '#222228',
          divider: '#26262E',
          green: '#1DB954',
          greenBright: '#1ED760',
          greenSoft: '#153120',
        },
      },
    },
  },
  plugins: [],
};
