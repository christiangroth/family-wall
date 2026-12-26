(function(){var d=document.documentElement,m=matchMedia('(prefers-color-scheme: light)'),q=(location.search.match(/[?&]theme=(dark|light)/)||[])[1],st;
try{st=localStorage.getItem('wall-theme')}catch(e){}
var o=q||(st==='dark'||st==='light'?st:null);
function ap(){d.setAttribute('data-theme',o||(m.matches?'light':'dark'))}
ap();
if(m.addEventListener)m.addEventListener('change',ap);
window.__setTheme=function(t){o=t;try{localStorage.setItem('wall-theme',t);localStorage.setItem('theme',t)}catch(e){}ap()};
})();
