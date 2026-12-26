/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        ink: '#132b2b',
        moss: '#284f45',
        mint: '#dcefe4',
        cream: '#f6f4ed',
        amber: '#d99b47',
      },
      fontFamily: { sans: ['Inter', 'ui-sans-serif', 'system-ui'] },
      boxShadow: { soft: '0 18px 50px rgba(19, 43, 43, .08)' },
    },
  },
  plugins: [],
}
