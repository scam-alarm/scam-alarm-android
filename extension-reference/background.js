/**
 * Scam Alarm — background.js (Service Worker)
 *
 * Handles ping messages from content.js to confirm the
 * extension service worker is alive and responsive.
 *
 * All email scanning logic lives in content.js.
 * All alert sending logic lives in content.js.
 * This file has no external dependencies.
 */

"use strict";

chrome.runtime.onMessage.addListener(function (message, sender, sendResponse) {
  if (message && message.type === "ping") {
    sendResponse({ pong: true });
  }
});
