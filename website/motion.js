(() => {
  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const canObserve = 'IntersectionObserver' in window;
  const revealSelector = [
    '.hero-panel', '.platform-strip', '.section-heading', '.integration-item',
    '.replay-scroll-controls', '.replay-card', '.replay-caption', '.tv-panel',
    '.section-topline', '.track-card', '.album-card', '.closing-cta',
    '.subpage-intro', '.doc-toc', '.doc-content > section', '.doc-content > section > *',
    '.legal-copy > *', '.app-view > *', '.app-view .app-shelf-card',
    '.app-view .app-track-row', '.site-footer'
  ].join(',');

  if (!canObserve || reduceMotion) return;

  const observer = new IntersectionObserver((entries) => {
    entries.forEach((entry) => {
      entry.target.classList.toggle('is-revealed', entry.isIntersecting);
    });
  }, { threshold: 0.08, rootMargin: '0px 0px -7% 0px' });

  function prepare(root) {
    const nodes = [];
    if (root instanceof Element && root.matches(revealSelector)) nodes.push(root);
    if (root.querySelectorAll) nodes.push(...root.querySelectorAll(revealSelector));
    nodes.forEach((node) => {
      if (node.hasAttribute('data-reveal')) return;
      node.setAttribute('data-reveal', '');
      observer.observe(node);
    });
  }

  prepare(document);
  document.documentElement.classList.add('motion-ready');

  const additions = new MutationObserver((changes) => {
    changes.forEach((change) => change.addedNodes.forEach((node) => {
      if (node instanceof Element) prepare(node);
    }));
  });
  additions.observe(document.body, { childList: true, subtree: true });

  let scrollQueued = false;
  const updateHeader = () => {
    document.body.classList.toggle('has-scrolled', window.scrollY > 26);
    scrollQueued = false;
  };
  window.addEventListener('scroll', () => {
    if (scrollQueued) return;
    scrollQueued = true;
    window.requestAnimationFrame(updateHeader);
  }, { passive: true });
  updateHeader();
})();
