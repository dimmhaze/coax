const tocLinks = [...document.querySelectorAll('.doc-toc a')];

if (tocLinks.length && 'IntersectionObserver' in window) {
  const observer = new IntersectionObserver((entries) => {
    const visible = entries
      .filter((entry) => entry.isIntersecting)
      .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top)[0];
    if (!visible) return;

    tocLinks.forEach((link) => {
      if (link.hash === `#${visible.target.id}`) {
        link.setAttribute('aria-current', 'true');
      } else {
        link.removeAttribute('aria-current');
      }
    });
  }, { rootMargin: '-20% 0px -65% 0px' });

  document.querySelectorAll('.doc-content section').forEach((section) => observer.observe(section));
}
