/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        brand: {
          50: '#f0fdf4',
          100: '#dcfce7',
          500: '#22c55e',
          600: '#16a34a',
          700: '#15803d',
          800: '#166534',
          900: '#14532d',
        },
        impact: {
          50: '#fefce8',
          100: '#fef9c3',
          500: '#eab308',
          600: '#ca8a04',
          700: '#a16207',
        },
        heritage: {
          maroon: {
            50: '#FBF5F4',
            100: '#F6EAE7',
            200: '#ECD5D0',
            300: '#DCB2AA',
            400: '#C27D72',
            500: '#993E34',
            600: '#83281F',
            700: '#6D1E17',
            800: '#5A1612',
            900: '#46110D',
            950: '#2D0A08',
          },
          cream: {
            50: '#FDFBF7',
            100: '#FAF5EE',
            200: '#F3EBDD',
            300: '#E8DCB7',
          },
          sand: {
            50: '#F8F4EE',
            100: '#F2E9DD',
            200: '#E7D9C6',
            300: '#D5C1A6',
          },
          terracotta: {
            400: '#D9734F',
            500: '#C45A34',
            600: '#A94320',
            700: '#8E3314',
          },
          gold: {
            400: '#E2B857',
            500: '#C68A36',
            600: '#9E671E',
          },
          espresso: {
            700: '#4D3025',
            800: '#382017',
            900: '#24140E',
            950: '#150A06',
          },
        },
      },
      fontFamily: {
        serif: ['"Playfair Display"', '"Cormorant Garamond"', 'Georgia', 'serif'],
        sans: ['"Plus Jakarta Sans"', 'Inter', 'system-ui', 'sans-serif'],
        heading: ['"Playfair Display"', 'serif'],
      },
      boxShadow: {
        'glass': '0 8px 32px 0 rgba(0, 0, 0, 0.08)',
        'heritage': '0 10px 30px -5px rgba(90, 22, 18, 0.12)',
        'card': '0 2px 12px -2px rgba(56, 32, 23, 0.06)',
      }
    },
  },
  plugins: [],
}
