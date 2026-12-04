/** @type {import('tailwindcss').Config} */
// Línea gráfica de vanguardteam.com: azul acero #558BA5, petróleo #30586A, pizarra #3C4651,
// celeste #E5ECF4, dorado #F2CF68. Títulos Poppins 600, texto Lato, botones en píldora.
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        marca: { 50: '#f2f6f9', 100: '#e5ecf4', 200: '#c9d9ea', 300: '#82c1df', 500: '#6ba6c2', 600: '#558ba5', 700: '#30586a', 900: '#203c49' },
        oro: { 100: '#fbf1d2', 400: '#f2cf68', 600: '#a8841c' },
        hoja: { 50: '#eef6f1', 100: '#dcefe3', 600: '#2f7d55', 700: '#24623f' },
        ambar: { 50: '#fdf5ea', 100: '#f9e8cf', 600: '#a2610e', 700: '#7f4c0b' },
        tinta: { 400: '#8a95a1', 500: '#5f6b77', 700: '#3c4651', 900: '#2b333c' },
        linea: '#d8e1ea',
        fondo: '#f4f7fa',
      },
      fontFamily: {
        sans: ['Lato', 'system-ui', '-apple-system', '"Segoe UI"', 'sans-serif'],
        titulo: ['Poppins', 'system-ui', 'sans-serif'],
        mono: ['ui-monospace', 'Menlo', 'monospace'],
      },
    },
  },
  plugins: [],
}
