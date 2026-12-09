// Verbatim copy of the two scoring pieces of the live Chrome extension's content.js
// (the bundled build pasted by Jon on 9 Dec 2026). Nothing here is edited except
// the line breaks between the two pieces. Used ONLY to produce expected scores for
// the Kotlin tests. When the real content.js is available, generate_expected.js
// reads these pieces straight out of it instead, and checks they still match.
//
// Piece 1: C, the compiled keyword patterns (needs `t` = the rules object, `M` = a destructuring helper).
// Piece 2: K, the scorer (needs `C` and `P` = Babel's array-iterator helper).
// The Web Risk key, server URL and Gmail DOM code are NOT copied.

module.exports.SEGMENT_C = 'var C=Object.entries(t).map((function(t){var e=M(t,2),r=e[0],n=e[1],o=(n.keywords||[]).slice().sort((function(t,e){return e.length-t.length})).map((function(t){return{text:t,re:new RegExp("(^|[^A-Za-z0-9_])"+(t.replace(/[.*+?^${}()|[\\]\\\\]/g,"\\\\$&")+"($|[^A-Za-z0-9_])"),"i")}}));return{id:r,weight:n.weight||10,patterns:o,description:n.description||""}}));';

module.exports.SEGMENT_K = String.raw`function K(t){var e,r=arguments.length>1&&void 0!==arguments[1]?arguments[1]:{},n=(t||"").toLowerCase().replace(/<[^>]*>/g," ").replace(/[^\w@.\-\s:/]/g," ").replace(/\s+/g," ").trim(),o=[],i={},a=0,u=P(C);try{for(u.s();!(e=u.n()).done;){var c,s=e.value,l=P(s.patterns);try{for(l.s();!(c=l.n()).done;){var f=c.value;f.re.test(n)&&(i[s.id]=(i[s.id]||0)+1,a+=s.weight,o.push({category:s.id,phrase:f.text,weight:s.weight}))}}catch(t){l.e(t)}finally{l.f()}}}catch(t){u.e(t)}finally{u.f()}if(function(t){return/\b\d{1,3}(?:\.\d{1,3}){3}\b/.test(t)}(n)&&(a+=30,o.push({heuristic:"link_ip_found",weight:30})),r.senderDomain){var h=function(t){for(var e,r=[],n=/(?:https?:\/\/|www\.)[\w\-@:%._\+~#=]{2,256}\/[^\s"']*|(?:https?:\/\/)?([a-z0-9\-]+\.)+[a-z]{2,6}(?:\/[^\s"']*)?/gi;null!==(e=n.exec(t));)try{var o=e[0];o.startsWith("http")||(o="http://"+o);var i=new URL(o);r.push(i.hostname)}catch(t){}return Array.from(new Set(r))}(n);if(h.length)h.some((function(t){return!t.includes(r.senderDomain)&&r.senderDomain&&!r.senderDomain.includes(t)}))&&(a+=15,o.push({heuristic:"link_domain_mismatch",weight:15}));if(r.displayName){var p=r.displayName.toLowerCase(),v=r.senderDomain.split(".").slice(-2).join(".");p.includes(v.split(".")[0])||(a+=25,o.push({heuristic:"display_vs_email_mismatch",weight:25}))}}return{score:a,level:a>=80?"high":a>=40?"medium":"low",matches:o}}`;
