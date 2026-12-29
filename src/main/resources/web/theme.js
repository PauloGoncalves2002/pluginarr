'use strict';

/** Runs before the page is shown, so that it does not flash in the other colours. */
function useTheme() {
  const theme = localStorage.getItem('theme');
  if (theme === 'light' || theme === 'dark') document.documentElement.dataset.theme = theme;
  else delete document.documentElement.dataset.theme;
}
useTheme();
