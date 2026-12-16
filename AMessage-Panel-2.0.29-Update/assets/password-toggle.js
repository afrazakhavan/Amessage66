(function () {
  'use strict';

  var eyeSvg = '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>';
  var eyeOffSvg = '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m3 3 18 18"/><path d="M10.6 10.6a2 2 0 0 0 2.8 2.8"/><path d="M9.9 5.2A10.8 10.8 0 0 1 12 5c7 0 10 7 10 7a15.8 15.8 0 0 1-3.1 4.1"/><path d="M6.2 6.2C3.4 8 2 12 2 12s3 7 10 7a10 10 0 0 0 3-.5"/></svg>';

  function setToggleState(button, visible) {
    button.setAttribute('aria-label', visible ? 'مخفی کردن رمز عبور' : 'نمایش رمز عبور');
    button.setAttribute('aria-pressed', visible ? 'true' : 'false');
    button.title = visible ? 'مخفی کردن رمز' : 'نمایش رمز';
    button.innerHTML = visible ? eyeOffSvg : eyeSvg;
  }

  function enhancePasswordInput(input) {
    if (input.dataset.passwordToggle === '1') return;

    var wrapper = input.closest('.pass-wrap');
    if (!wrapper) {
      wrapper = document.createElement('div');
      wrapper.className = 'pass-wrap';
      input.parentNode.insertBefore(wrapper, input);
      wrapper.appendChild(input);
    }

    var button = wrapper.querySelector('.pass-toggle');
    if (!button) {
      button = document.createElement('button');
      button.type = 'button';
      button.className = 'pass-toggle';
      button.addEventListener('click', function () {
        var show = input.type === 'password';
        var cursor = null;
        try { cursor = input.selectionStart; } catch (e) {}
        input.type = show ? 'text' : 'password';
        setToggleState(button, show);
        try {
          input.focus({ preventScroll: true });
          if (cursor !== null) input.setSelectionRange(cursor, cursor);
        } catch (e) {}
      });
      wrapper.appendChild(button);
    }

    setToggleState(button, input.type === 'text');
    input.dataset.passwordToggle = '1';
  }

  function enhancePasswordInputs(root) {
    if (!root || (root.nodeType !== 1 && root.nodeType !== 9)) return;
    if (root.nodeType === 1 && root.matches('input[type="password"]')) {
      enhancePasswordInput(root);
    }
    if (typeof root.querySelectorAll === 'function') {
      root.querySelectorAll('input[type="password"]').forEach(enhancePasswordInput);
    }
  }

  function initialize() {
    enhancePasswordInputs(document);
    if (!document.body || typeof MutationObserver === 'undefined') return;
    var observer = new MutationObserver(function (mutations) {
      mutations.forEach(function (mutation) {
        mutation.addedNodes.forEach(enhancePasswordInputs);
      });
    });
    observer.observe(document.body, { childList: true, subtree: true });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initialize, { once: true });
  } else {
    initialize();
  }
})();
