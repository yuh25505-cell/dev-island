# 岛屿机 自定义组件教程

## 1. 快速开始
- 进入桌面编辑模式，打开「组件库」。
- 点右上角「新建」，选一个尺寸，给组件起名字（名字随便起，不限制）。
- 自动进入编辑页，页面最上面是实时预览。
- 在「代码」里分别填「网页结构」「样式」「脚本」，每次点「保存」，预览马上变。
- 写好后点「返回」回到组件库，在「我的组件」里点「添加」，组件就放到桌面了。
- 别人给你的组件：点组件库右上角「导入」。
只想做静态装饰，写网页结构和样式就够了；想让它会动、会点、会记东西，再加脚本。
写错了，预览下面会出现红色提示，告诉你哪里出错。

## 2. 尺寸
桌面是 4 列 6 行，组件宽 1 到 4 格，高 1 到 6 格。
新建时可选：1×1、2×1、2×2、4×1、4×2、2×3、4×3、2×4、4×4。
想改尺寸：编辑页「基本」里点「尺寸」，先选宽再选高；或者在桌面编辑模式点组件右上角的按钮，选「更改尺寸」。
桌面放不下时会提示「放不下了」。
外框固定是长方形，里面想做圆形、爱心、星星、花瓣都行，用 `border-radius`、`clip-path`、`transform` 来做。
改尺寸后组件会重新运行，脚本里的变量会回到初始值，但用 `widget.setState` 存的东西不会丢。
脚本里用 `widget.width` 和 `widget.height` 可以拿到组件实际的宽和高。
### 想做正方形（和内置组件对齐）
桌面的格子不是正方形，每格的高比宽大一点，所以 2×2 的区域其实是「宽略小于高」的长方形。内置组件的做法是：取宽和高里较短的那条边当边长，画一个正方形，贴在这块区域的左上角。
想让自己的组件和内置组件对齐，就这样写：
```html
<div class="wrap">
  <div class="card" id="card">你的内容</div>
</div>
```
```css
* { margin: 0; padding: 0; box-sizing: border-box; }
.wrap { width: 100%; height: 100%; display: flex; align-items: flex-start; justify-content: flex-start; }
.card { flex-shrink: 0; overflow: hidden; }
```
```js
var card = document.getElementById('card');
var s = Math.min(widget.width, widget.height);
card.style.width = s + 'px';
card.style.height = s + 'px';
card.style.borderRadius = Math.round(s * 0.22) + 'px';
card.style.padding = Math.round(s * 0.09) + 'px';
```
- 圆角用边长的 22% 左右，和内置组件最接近。
- 字号、间距也用 `s` 乘一个比例来算（比如 `s * 0.1`），这样换尺寸也好看。
- 想要居中就把 `.wrap` 的两个 `flex-start` 改成 `center`，但这样会和内置组件上下错开。
- 只有想要正方形时才这样做。想铺满整块区域，就照常写 `width:100%;height:100%`。

## 3. 网页结构、样式、脚本怎么写
### 只写内容，不写外壳
不要写 html、head、body 标签，直接从内容开始：
```html
<div class="card">
  <h3>你好</h3>
  <p>这是我的卡片</p>
</div>
```
### 样式
样式只管这个组件，不会影响桌面，桌面也不会影响它。写 `body{...}` 或 `*{...}` 都安全。
`body` 默认已经撑满整个组件，没有边距，文字颜色会自动跟着日间或夜间变。想铺满就写 `width:100%;height:100%`，或者用 flex。
想去掉默认间距，可以写：
```css
* { margin: 0; padding: 0; box-sizing: border-box; }
```
### 脚本
脚本写在「脚本」那一栏，不用再包 script 标签。网页结构里直接写 script、style 标签也行。
脚本在网页结构建好之后才运行，所以直接用 `document.getElementById` 就能找到元素，不用等加载。
```js
document.getElementById('btn').onclick = function () {
  widget.toast('你好');
};
```
### 脚本能用的写法
- 变量 `let` `const` `var`，箭头函数，模板字符串，解构，展开，`?.`，`??`，`async` 和 `await`。
- 数学 `Math`，日期 `Date`，`JSON`，数组和字符串的常用方法，`Object.keys` `Object.values` `Object.entries` `Object.assign`。
- 定时器 `setTimeout` `setInterval`，动画帧 `requestAnimationFrame`。
- 读手机真实数据（电量、手机信息、天气）`device`，见第 9 章。
- 暂时不支持：`class`、正则表达式（像 /abc/ 这种写法）、`Map`、`Set`、`Symbol`、生成器、联网。
- `console.log` 在组件里看不到。想看结果，用 `widget.toast('内容')`，或者写到元素的文字里。
- `alert` 会变成一条提示，`confirm` 永远返回 true，`prompt` 返回空。
- 日期写成 `2026-06-01` 这样，会按手机本地时间的 0 点算。
### 能用的标签
`div` `span` `p` `h1` 到 `h6` `ul` `ol` `li` `a` `b` `i` `em` `strong` `small` `code` `pre` `br` `hr` `img` `button` `label` `input` `textarea` `canvas` `progress`
- `input` 支持文字框、复选框、单选框、按钮。
- 不会显示出来：`svg`、`video`、`audio`、`select`、`input` 的滑块和取色器、`iframe`。
- 表格标签（`table` `tr` `td`）不会排成表格，请改用 grid 或 flex。
- 画图请用 `canvas`，见第 5 章。
### 能用的样式
- 选择器：标签、`.类名`、`#id`、`[属性]`、后代、`>`、`+`、`~`、`:not()`、`:first-child`、`:last-child`、`:only-child`、`:nth-child()`、`:nth-last-child()`、`:empty`、`:checked`、`:disabled`、`:enabled`。
- `:hover` 和 `:active` 都表示「手指正按着」，用法见第 5 章。
- 不支持：`::before`、`::after`、`:focus`。
- 排版：`display` 的 block、inline、inline-block、flex、inline-flex、grid、none；`position` 的 relative、absolute、fixed（fixed 和 absolute 一样）；`z-index`、`overflow`、`width`、`height`、`min-` 和 `max-` 尺寸、`margin`、`padding`、`box-sizing`、`aspect-ratio`。
- flex 的方向、换行、对齐、`gap`、`flex-grow`、`flex-shrink`、`flex-basis`、`order` 都能用。
- grid 能用 `grid-template-columns`、`grid-template-rows`、`grid-auto-rows`、`grid-column`、`grid-row`（含 span）、`gap`。
- 不支持：`float`、table 布局、`sticky`。
- 外观：`background`（颜色、线性渐变、径向渐变、图片、size、position、repeat、多层）、`border` 和四个角的圆角、`box-shadow`（含 inset）、`opacity`、`visibility`、`clip-path`、`transform`（translate、scale、rotate）、`transform-origin`。
- 暂不支持：`filter`、`backdrop-filter`、`mix-blend-mode`、`conic-gradient`、skew、3D 变形。
- 文字：`font-size`、`font-weight`、`font-style`、`font-family`（只认 monospace、serif、sans-serif、cursive 这几类，不能引入字体）、`color`、`text-align`、`text-decoration`、`line-height`、`letter-spacing`、`text-shadow`、`text-transform`、`white-space`、`text-overflow:ellipsis`、`-webkit-line-clamp`。
- 图片：`object-fit`、`object-position`。
- 单位：`px` `%` `em` `rem` `pt` `vw` `vh` `vmin` `vmax`，还有 `calc()`。
- 颜色：`#十六进制`（3、4、6、8 位）、`rgb()`、`rgba()`、`hsl()`、`hsla()`、常见英文颜色名、`transparent`、`currentColor`。
- 变量：`var(--名字)`，在 `body` 或任何元素上定义都行。
- 动画：`@keyframes`、`animation`、`transition`，透明度、位移、缩放、旋转、颜色、尺寸这些常见的都能动。
- 日夜间：`light-dark(日间值, 夜间值)` 和 `@media (prefers-color-scheme: dark)`，见第 7 章。

## 4. 图片
图片不直接写在代码里，而是用占位名，让用户自己换。
- 编辑页「用户可换的图片」点「添加」，先填图片名称（英文、数字、下划线，比如 poster），再填显示的名字（给用户看的，比如 海报）。
- 在网页结构或样式里用 `{{名称}}` 引用。
- 图片是桌面上这个组件自己选的：桌面编辑模式点组件右上角按钮，选「组件内容」，选相册图片或填图片链接，再保存。
- 没选图片时 `{{名称}}` 是空的。组件库和编辑页的预览里也没有图片。
```html
<div class="top">
  <img src="{{stamp}}" class="stamp">
  <div class="title">周末去哪玩</div>
</div>
```
```css
.top {
  background: url({{wallpaper}}) center/cover no-repeat;
}
.stamp {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  object-fit: cover;
}
```
- 同一个名称在网页结构和样式里都能用。
- 想让图片铺满：背景图用 `center/cover no-repeat`，`img` 用 `width:100%;height:100%;object-fit:cover`。
- `canvas` 里暂时不能画图片（`drawImage` 没有效果），要用图片请用 `img` 或 `background-image`。

## 5. 互动与动画
### 只靠样式
```css
.chip { transition: transform .15s, background .15s; }
.chip:active { transform: scale(.92); background: #ffd6e0; }
@keyframes breathe {
  0%, 100% { transform: scale(1); opacity: .6; }
  50% { transform: scale(1.12); opacity: 1; }
}
.dot { animation: breathe 3s ease-in-out infinite; }
```
`:active` 只在「带点击脚本」的元素上才有按下效果：元素自己，或者它里面的元素，要写过 `onclick` 之类的脚本。想让一个元素有按下效果又不做别的事，写一行空的就行：
```js
document.getElementById('btn').onclick = function () {};
```
### 点击
```js
var box = document.getElementById('box');
box.onclick = function (e) {
  box.classList.toggle('open');
};
box.addEventListener('click', function (e) {
  widget.toast('点到了');
});
```
- 支持的事件：`click`、`touchstart`、`touchend`、`pointerdown`、`pointerup`、`mousedown`、`mouseup`、`input`、`change`。
- 事件里能用 `e.target`、`e.clientX`、`e.clientY`、`e.preventDefault()`、`e.stopPropagation()`。
- 不支持：拖动、滑动、长按、双击、键盘事件、滚动。
- 文字框 `input` 和 `textarea` 可以输入，输入时触发 `input` 事件，用 `el.value` 读内容。
- 要做展开收起、多状态切换，推荐用 `classList.toggle('名字')`，再在样式里写 `.名字` 的效果。
- 桌面编辑模式下点击会被屏蔽（这样才能拖动和删除），退出编辑模式后恢复。组件库里的预览不能点，编辑页里的预览可以点。
### 定时器和即时更新
```html
<div id="hello"></div>
```
```js
var el = document.getElementById('hello');
function update() {
  var h = new Date().getHours();
  el.textContent = h < 6 ? '夜深了' : h < 12 ? '早上好' : h < 18 ? '下午好' : '晚上好';
}
update();
setInterval(update, 60000);
```
### 改样式、增删元素
```js
var el = document.getElementById('box');
el.style.background = 'pink';
el.style.setProperty('--accent', '#ff5d9e');
el.classList.add('on');
var item = document.createElement('div');
item.textContent = '新来的';
el.appendChild(item);
el.innerHTML = '<b>直接换内容</b>';
```
还能用 `querySelector`、`querySelectorAll`、`closest`、`remove`、`setAttribute`、`dataset` 等常用方法。
### 再次播放一个动画
给元素重新设置一次 `animation` 就会重新播放。下面是点一下左右抖一下：
```css
@keyframes shake {
  0%, 100% { transform: translateX(0); }
  25% { transform: translateX(-6px); }
  75% { transform: translateX(6px); }
}
```
```js
var card = document.getElementById('card');
card.onclick = function () {
  card.style.animation = 'none';
  requestAnimationFrame(function () {
    card.style.animation = 'shake .4s ease';
  });
};
```
### 画布 canvas
下面画一个会自己转圈的进度环：
```html
<canvas id="ring"></canvas>
```
```css
canvas { display: block; }
```
```js
var c = document.getElementById('ring');
var S = Math.min(widget.width, widget.height);
c.width = S;
c.height = S;
c.style.width = S + 'px';
c.style.height = S + 'px';
var ctx = c.getContext('2d');
var dark = widget.isDark;
widget.onThemeChange(function (d) { dark = d; });
var p = 0;
function draw() {
  var r = S / 2;
  ctx.clearRect(0, 0, S, S);
  ctx.lineWidth = S * 0.1;
  ctx.lineCap = 'round';
  ctx.strokeStyle = dark ? '#3a3a3c' : '#e5e5ea';
  ctx.beginPath();
  ctx.arc(r, r, r * 0.8, 0, Math.PI * 2);
  ctx.stroke();
  ctx.strokeStyle = '#34c759';
  ctx.beginPath();
  ctx.arc(r, r, r * 0.8, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * p);
  ctx.stroke();
  p = p >= 1 ? 0 : p + 0.005;
  requestAnimationFrame(draw);
}
requestAnimationFrame(draw);
```
- `canvas` 的 `width`、`height` 属性是画布的像素大小，样式里的宽高是显示大小。上面的写法是两个一起设成同样的数。
- 能用的画法：`fillRect` `strokeRect` `clearRect`；路径 `beginPath` `moveTo` `lineTo` `arc` `arcTo` `ellipse` `rect` `roundRect` `quadraticCurveTo` `bezierCurveTo` `closePath`，再 `fill` `stroke` `clip`；文字 `fillText` `strokeText` `measureText`；变换 `translate` `rotate` `scale` `transform` `setTransform` `save` `restore`；渐变 `createLinearGradient` `createRadialGradient`；还有阴影、虚线、`globalAlpha`、`globalCompositeOperation`。
- 画圆用 `arc(x, y, r, 0, Math.PI * 2)`。
- 圆环进度：`arc` 从 `-Math.PI / 2`（正上方）开始，画到 `-Math.PI / 2 + Math.PI * 2 * 进度`，再把 `lineCap` 设成 `'round'` 就是圆头。
- 想「挖掉」一块（比如做月牙、做图钉中间的孔）：先画好形状，再把 `globalCompositeOperation` 设成 `'destination-out'`，画要挖掉的形状，最后改回 `'source-over'`。
- 不支持：`drawImage`、`getImageData`、图案填充。

## 6. 存档（计数器、记录）
想做关掉再打开还记得上次状态的组件，用 `widget` 的存档功能。每个放在桌面上的组件有自己独立的存档。
- `widget.onReady(函数)`：组件启动好之后执行。
- `widget.getState('名字')`：读一项，返回 Promise，用 `await` 或 `.then` 拿结果。
- `widget.getAllState()`：一次读出全部，返回 Promise，结果是个对象。
- `widget.setState('名字', 值)`：写入，大约半秒后真正存下，连续写只留最后一次，放心在动画里写。
- `widget.clearState('名字')`：删一项。
- `widget.clearState()`：清空全部。
- `localStorage` 和 `sessionStorage` 也能用，存在同一份存档里，只能存文字。
值可以是数字、文字、true/false、数组、对象，不能是函数。
```html
<div id="tone">点我换颜色</div>
```
```js
var colors = ['#ff6b6b', '#4dabf7', '#51cf66', '#ffd43b'];
widget.onReady(async function () {
  var i = (await widget.getState('tone')) ?? 0;
  var el = document.getElementById('tone');
  el.style.background = colors[i];
  el.onclick = function () {
    i = (i + 1) % colors.length;
    el.style.background = colors[i];
    widget.setState('tone', i);
  };
});
```
重点：
- 读存档的代码放进 `widget.onReady` 里。
- 第一次读到的是空值，用 `??` 给默认值，比如 `x ?? 100`。
- 同一个组件在桌面放两个，各有各的存档，不会互相影响。
- 改代码不会清存档。想清掉：桌面编辑模式点组件右上角按钮，选「清除存档」。
- 把组件从桌面移走，它的存档会一起清掉。
- 脚本里的变量不会保留，改尺寸、改内容、重新运行后都会重新开始，需要留下的一定要用 `setState`。
- 组件不在桌面显示时，定时器不会跑。想做「不看的时候也在变化」的东西，就存一个时间，下次打开时算过去了多久。

## 7. 日间与夜间
- 组件自动跟着岛屿机当前的日间或夜间走（跟随系统、手动切换都一样）。切换时组件不会重新运行。
- 默认文字颜色已经会自动换，不用管。
- 写颜色时用 `light-dark(日间值, 夜间值)`，一句话搞定两种颜色。
- 也可以单独写夜间的样式：`@media (prefers-color-scheme: dark) { ... }`。
```css
.card {
  background: light-dark(#ffffff, #2c2c2e);
  color: light-dark(#222222, #f2f2f7);
  border: 1px solid light-dark(#00000014, #ffffff1f);
}
@media (prefers-color-scheme: dark) {
  .tip { opacity: .7; }
}
```
- 脚本里：`widget.isDark` 只是组件启动时的值。之后要跟着切换，请用 `widget.onThemeChange(function (dark) { ... })` 拿新值。
- `window.matchMedia('(prefers-color-scheme: dark)').matches` 每次调用都是最新的。

## 8. 让用户填内容
做昵称卡、座右铭卡、目标倒数这类要用户填自己内容的组件，不用让用户去改代码，用「用户可填的内容」。
### 作者怎么设置
- 编辑页「用户可填的内容」点「添加」，分三步填：内容名称（英文、数字、下划线、横线）、显示的名字、默认内容。
- 在网页结构和样式里写 `{{内容名称}}`，会被换成用户填的文字。
- 内容名称不能和图片名称重复。
### 用户怎么填
- 桌面编辑模式点组件右上角按钮，选「组件内容」，每一项都有输入框，保存后组件重新运行。
- 「恢复默认」会回到作者写的默认内容。
- 同一个组件在桌面放两个，可以各填各的。
### 注意
- 填进去的都是文字。日期让用户填成 `2026-06-01` 这样，数字就填数字，颜色填成 `#d34d74` 这样。
- `{{内容名称}}` 只在网页结构和样式里有效，脚本里不会被替换。脚本要用的话，先放进元素的 `data-` 属性，再用 `dataset` 读：
```html
<div id="root" data-nickname="{{nickname}}" data-motto="{{motto}}"></div>
```
```js
var root = document.getElementById('root');
var nickname = root.dataset.nickname;
var motto = root.dataset.motto;
```
### 用「可填内容」还是用「存档」
- 用户要手动输入的资料（昵称、目标、称呼、主题色）：用可填内容。
- 组件自己累积的数据（点击次数、累计时长、连续打卡天数）：用存档。
- 两个可以一起用：可填内容放初始资料，存档放运行中变化的状态。

## 9. 读取手机真实数据
组件可以读手机本身的数据，比如真实电量、手机型号、剩余空间、当地天气。这些数据来自手机和网络，不是岛屿机里的内容，所以做电量卡、手机信息卡、天气卡都可以。
脚本里直接用全局的 `device`，不需要先 `onReady`。电量和手机信息不需要任何权限；天气要联网，定位是可选的（见下面）。
### 电量 device.getBattery()
调用后马上拿到一个对象（不是 Promise，不用 `await`）：
```js
var b = device.getBattery();
// b.available   能不能读到电量，true 或 false
// b.level       电量百分比，0 到 100
// b.charging    是不是正在充电（充满了也算 true）
// b.full        是不是已经充满
// b.plugged     充电方式："none" 没插电，"ac" 插电源，"usb" 接 USB，"wireless" 无线充电
// b.status      状态："charging" 充电中，"discharging" 放电中，"full" 已充满，"notcharging" 没在充电，"unknown" 不知道
// b.temperature 电池温度，单位摄氏度，读不到是 -1
// b.voltage     电池电压，单位伏，读不到是 -1
```
### 手机信息 device.getInfo()
同样马上拿到一个对象：
```js
var i = device.getInfo();
// i.brand        品牌，比如 Xiaomi
// i.model        型号
// i.android      安卓版本，比如 14
// i.sdk          安卓版本号（数字）
// i.language     手机语言，比如 zh-CN
// i.timezone     时区，比如 Asia/Shanghai
// i.storageTotal 存储总空间，单位 GB
// i.storageFree  存储剩余空间，单位 GB
// i.memoryTotal  内存总量，单位 GB
// i.memoryFree   内存剩余，单位 GB
```
### 天气 device.getWeather()
同样马上拿到一个对象。天气是岛屿机自己在后台定位、联网查询、存起来的，脚本拿到的是现成结果，不用也不能自己联网。
```js
var w = device.getWeather();
// w.available    有没有天气数据，true 或 false
// w.status       "ok" 正常，"loading" 正在查，"error" 查不到（没网或失败）
// w.permission   用户有没有允许定位，true 或 false
// w.precise      true 表示用手机定位，false 表示按网络地址大概定位（只到城市）
// w.temperature  现在的温度，单位摄氏度，整数
// w.condition    天气文字：晴、多云、阴、雾、小雨、中雨、大雨、冻雨、阵雨、暴雨、小雪、中雪、大雪、雪、阵雪、雷阵雨
// w.code         天气代码（数字），一般用不到
// w.min          今天最低温度
// w.max          今天最高温度
// w.air          空气质量文字：优、良、轻度污染、中度污染、重度污染、严重污染，查不到是空字符串
// w.aqi          空气质量数字，查不到是 -1
// w.city         地点名，比如 天河区，查不到是空字符串
// w.updated      上次更新的时间（毫秒时间戳）
// w.isDay        现在是不是白天，true 或 false
```
还有 `device.requestLocation()`：没允许定位时，弹出系统的「允许定位」提示。已经允许了，或者弹出了提示，返回 true；弹不出来返回 false。
- 第一次用的时候还没有数据，`w.available` 是 false，过几秒再读就有了。所以要用 `setInterval` 每 5 秒读一次，只是读现成结果，不耗流量。
- 数据每 15 分钟自动更新一次。上次的结果存在手机里，重新打开 App 马上就有。
- 没允许定位时，按网络地址大概定位到城市，天气照样能看，只是不够精确。想更精确，可以让用户点一下组件，脚本里调用 `device.requestLocation()`。
- 点击在桌面编辑模式下不生效，组件库里的预览也不能点。
- 要有网络。没网时显示上次的结果，一次都没成功过的话 `w.status` 是 "error"。
- `w.isDay` 可以用来晴天画太阳、晚上画月亮。
- 地点名如果接口给的是繁体，手机不是繁体环境时会自动转成简体。
- 数据来源：天气和空气质量来自 Open-Meteo，地点名来自 BigDataCloud，没允许定位时的大概位置来自 ipwho.is。查询时会把位置发给它们。
- 空气质量用的是美国标准，数字和国内的天气软件可能对不上。
```js
var cityEl = document.getElementById('city');
var tempEl = document.getElementById('temp');
function render() {
  var w = device.getWeather();
  if (!w.available) {
    tempEl.textContent = '--';
    cityEl.textContent = w.status === 'error' ? '读取失败' : '加载中';
    return;
  }
  tempEl.textContent = w.temperature;
  cityEl.textContent = w.city || '当前位置';
}
document.getElementById('card').onclick = function () {
  if (!device.getWeather().permission) device.requestLocation();
};
render();
setInterval(render, 5000);
```
### 要注意
- 电量和手机信息不会自己刷新。想让电量一直是最新的，用 `setInterval` 每隔一会儿再读一次（比如 30 秒）。
- 组件不在桌面显示时，定时器不会跑，回到桌面后才会接着按定时再读。
- 读不到的数字项是 -1（天气的温度读不到是 -999），文字项是空字符串。电量先看 `b.available`，天气先看 `w.available`，是 false 就显示「--」。
- 组件库、编辑页的预览里读到的也是真实数据。
- 这些数据只能读，不能改。
- `device` 只给这几项，不能读通讯录、相册、联网这类内容。
### 例子：电量卡（2×2）
```html
<div class="bat">
  <div class="title">电量</div>
  <div class="big"><span id="lv">--</span><span class="unit">%</span></div>
  <div class="bar"><div class="fill" id="fill"></div></div>
  <div class="sub" id="sub">--</div>
</div>
```
```css
.bat {
  width: 100%;
  height: 100%;
  box-sizing: border-box;
  padding: 14px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
  border-radius: 20px;
  background: light-dark(#f0fff4, #22322a);
}
.title { font-size: 11px; opacity: .6; letter-spacing: 1px; }
.big { font-size: 36px; font-weight: 800; }
.unit { font-size: 14px; font-weight: 600; }
.bar { height: 8px; border-radius: 4px; overflow: hidden; background: light-dark(#00000014, #ffffff1f); }
.fill { height: 100%; width: 0%; border-radius: 4px; background: #34c759; transition: width .4s; }
.sub { font-size: 10px; opacity: .6; }
```
```js
var lv = document.getElementById('lv');
var fill = document.getElementById('fill');
var sub = document.getElementById('sub');
function render() {
  var b = device.getBattery();
  if (!b.available) {
    lv.textContent = '--';
    fill.style.width = '0%';
    sub.textContent = '读不到电量';
    return;
  }
  lv.textContent = b.level;
  fill.style.width = b.level + '%';
  fill.style.background = b.charging ? '#34c759' : (b.level <= 20 ? '#ff3b30' : '#0a84ff');
  sub.textContent = (b.full ? '已充满' : b.charging ? '充电中' : '使用中') + ' · ' + b.temperature + '℃';
}
render();
setInterval(render, 30000);
```

## 10. 组件库
- 「内置组件」：日期、语录、单词、周历、相片，有预览，点「添加」放到桌面。
- 「我的组件」：点「添加」放到桌面；点「更多」可以编辑组件、重命名、复制组件、导出组件、删除组件。
- 预览是组件真实运行的样子，用的是默认内容，没有图片，不能点。
- 在组件库里删掉一个组件后，已经放在桌面上的会显示「组件已被删除」，需要你自己把它从桌面移走。

## 11. 导出与导入
### 导出
组件库里找到组件，点「更多」，选「导出组件」，再选「保存为文件」或「复制到剪贴板」。文件名是「组件名.island-widget.txt」。
- 包含：名称、尺寸、网页结构、样式、脚本、可填内容（含默认内容）、图片名称。
- 不包含：你选的图片、别人填的内容、存档。
### 导入
组件库右上角点「导入」，选「从文件导入」或「从剪贴板导入」。导入的组件会出现在「我的组件」最上面。
导入时只认内容里那一大段 `{ ... }`，前面多一行说明也没关系。所以可以直接让 AI 按下面的格式写：
```
ISLAND-WIDGET-V1
{
  "name": "组件名字",
  "cols": 2,
  "rows": 2,
  "html": "<div class=\"box\">你好</div>",
  "css": ".box{width:100%;height:100%;display:flex;align-items:center;justify-content:center}",
  "js": "",
  "fields": [
    { "key": "title", "label": "标题", "default": "你好" }
  ],
  "images": [
    { "key": "bg", "label": "背景图" }
  ]
}
```
- 这个格式里，换行要写成 `\n`，引号要写成 `\"`。
- `cols` 是 1 到 4，`rows` 是 1 到 6。
- `fields` 和 `images` 没有就写空的 `[]`。

## 12. 限制与常见错误
- 组件自己不能联网，`fetch` 会报错。不能读岛屿机里的其他数据、不能跳转页面、不能弹出新窗口。手机和天气数据只有第 9 章的 `device` 这几项。
- 浏览器里的 `IndexedDB`、`cookie` 没有，要存东西请用 `widget` 存档。
- 超出外框的内容会被裁掉。
- 网页结构、样式、脚本每一栏最多 20 万字。画布最大 4000×4000 像素。
- 脚本里写循环一定要有结束条件，不然组件会卡住。
- 出错时，编辑页预览下面会出现红色提示，会写明是样式出错还是脚本出错，以及第几行。
常见的坑：
- 在脚本里直接写 `{{名称}}`：不会被替换，要走 `data-` 属性。
- 写 `::before`、`::after`：不生效，用多放一个元素代替。
- 写 `class`、正则、`Map`、`Set`：会报错。
- 用 `svg` 画图：不会显示，改用 `canvas`。
- 用 `console.log` 看结果：看不到，改用 `widget.toast`。
- `:active` 没有反应：给元素加一行 `onclick`。
- 读 `widget.isDark` 想拿最新的日夜间：请用 `widget.onThemeChange`。
- 电量显示一直不变：`device.getBattery()` 只读一次，要放进 `setInterval` 里反复读。
- 天气一直是「加载中」：第一次查需要几秒，要用 `setInterval` 反复读；一直不出来请检查手机有没有网。
- 脚本里用到的元素，网页结构里要写上对应的 `id`，不然脚本会报错，后面的内容也不会显示。
- 做了「正方形」组件，但和内置组件对不齐：桌面格子不是正方形，请用第 2 章的写法，取较短的边当边长并贴在左上角。

## 13. 常用例子
### 13.1 拍立得相框（2×2）
可换的图片：`photo`。可填内容：`caption`（默认 今天也要开心）。
```html
<div class="polaroid">
  <div class="pic" style="background-image: url({{photo}})"></div>
  <div class="cap">{{caption}}</div>
</div>
```
```css
.polaroid {
  width: 100%;
  height: 100%;
  box-sizing: border-box;
  padding: 10px 10px 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  border-radius: 12px;
  background: light-dark(#ffffff, #2c2c2e);
  box-shadow: 0 2px 10px rgba(0,0,0,.15);
}
.pic {
  flex: 1;
  border-radius: 6px;
  background: #8883 center/cover no-repeat;
}
.cap {
  height: 22px;
  line-height: 22px;
  text-align: center;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: light-dark(#444444, #e5e5ea);
}
```
### 13.2 今年进度条（4×1）
不需要用户填任何东西，自己算今年过了多少。
```html
<div class="year">
  <div class="row"><span id="name">--</span><span id="pct">0%</span></div>
  <div class="track"><div class="bar" id="bar"></div></div>
  <div class="left" id="left"></div>
</div>
```
```css
.year {
  width: 100%;
  height: 100%;
  box-sizing: border-box;
  padding: 12px 16px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 8px;
  border-radius: 20px;
  background: light-dark(#f2f6ff, #222a3a);
}
.row { display: flex; flex-direction: row; justify-content: space-between; font-size: 14px; font-weight: 700; }
.track { height: 10px; border-radius: 5px; overflow: hidden; background: light-dark(#00000014, #ffffff1f); }
.bar { height: 100%; width: 0%; border-radius: 5px; background: linear-gradient(90deg, #5ac8fa, #0a84ff); }
.left { font-size: 11px; opacity: .6; }
```
```js
var y = new Date().getFullYear();
var start = new Date(y, 0, 1).getTime();
var end = new Date(y + 1, 0, 1).getTime();
function render() {
  var t = Date.now();
  var p = (t - start) / (end - start);
  var days = Math.ceil((end - t) / 86400000);
  document.getElementById('name').textContent = y + ' 年';
  document.getElementById('pct').textContent = Math.floor(p * 100) + '%';
  document.getElementById('bar').style.width = (p * 100) + '%';
  document.getElementById('left').textContent = '还剩 ' + days + ' 天';
}
render();
setInterval(render, 3600000);
```
### 13.3 喝水记录（2×2，存档加可填内容）
可填内容：`goal`（每天目标杯数，默认 8）。点一下加一杯，每天自动从 0 开始。
```html
<div class="water" id="water" data-goal="{{goal}}">
  <div class="title">今日喝水</div>
  <div class="num"><span id="n">0</span> / <span id="g"></span> 杯</div>
  <div class="cups" id="cups"></div>
  <div class="hint">点一下加一杯</div>
</div>
```
```css
.water {
  width: 100%;
  height: 100%;
  box-sizing: border-box;
  padding: 14px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 6px;
  border-radius: 20px;
  background: light-dark(#e8f7ff, #1f3340);
  transition: transform .15s;
}
.water:active { transform: scale(.97); }
.title { font-size: 11px; opacity: .6; }
.num { font-size: 22px; font-weight: 800; color: light-dark(#0a84ff, #64d2ff); }
.cups { display: flex; flex-direction: row; flex-wrap: wrap; justify-content: center; gap: 4px; }
.cup { width: 10px; height: 14px; border-radius: 3px; background: light-dark(#00000022, #ffffff2a); }
.cup.on { background: #0a84ff; }
.hint { font-size: 10px; opacity: .5; }
```
```js
var root = document.getElementById('water');
var goal = Math.max(1, Math.min(20, Number(root.dataset.goal) || 8));
var d = new Date();
var day = d.getFullYear() + '-' + (d.getMonth() + 1) + '-' + d.getDate();
var count = 0;
document.getElementById('g').textContent = goal;
var cupsEl = document.getElementById('cups');
var cups = [];
for (var i = 0; i < goal; i++) {
  var cup = document.createElement('div');
  cup.classList.add('cup');
  cupsEl.appendChild(cup);
  cups.push(cup);
}
function render() {
  document.getElementById('n').textContent = count;
  for (var j = 0; j < cups.length; j++) {
    if (j < count) cups[j].classList.add('on');
    else cups[j].classList.remove('on');
  }
}
widget.onReady(async function () {
  var saved = await widget.getAllState();
  if (saved.day === day) count = saved.count ?? 0;
  render();
});
root.onclick = function () {
  count += 1;
  render();
  widget.setState('day', day);
  widget.setState('count', count);
};
```
### 13.4 迷你时钟（2×2，画布）
整个时钟都画在画布上，背景是圆角正方形，和内置组件对齐。
```html
<canvas id="clock"></canvas>
```
```css
* { margin: 0; padding: 0; }
canvas { display: block; }
```
```js
var c = document.getElementById('clock');
var S = Math.min(widget.width, widget.height);
c.width = S;
c.height = S;
c.style.width = S + 'px';
c.style.height = S + 'px';
var ctx = c.getContext('2d');
var dark = widget.isDark;
widget.onThemeChange(function (v) {
  dark = v;
  draw();
});
function hand(angle, len, width, color) {
  var r = S / 2;
  ctx.strokeStyle = color;
  ctx.lineWidth = width;
  ctx.lineCap = 'round';
  ctx.beginPath();
  ctx.moveTo(r, r);
  ctx.lineTo(r + Math.sin(angle) * len, r - Math.cos(angle) * len);
  ctx.stroke();
}
function draw() {
  var r = S / 2;
  var now = new Date();
  var h = now.getHours() % 12 + now.getMinutes() / 60;
  var m = now.getMinutes() + now.getSeconds() / 60;
  var fg = dark ? '#f2f2f7' : '#1c1c1e';
  ctx.clearRect(0, 0, S, S);
  ctx.fillStyle = dark ? '#2c2c2e' : '#ffffff';
  ctx.beginPath();
  ctx.roundRect(0, 0, S, S, S * 0.22);
  ctx.fill();
  ctx.fillStyle = fg;
  for (var i = 0; i < 12; i++) {
    var a = i * Math.PI / 6;
    ctx.beginPath();
    ctx.arc(r + Math.sin(a) * r * 0.78, r - Math.cos(a) * r * 0.78, i % 3 === 0 ? S * 0.018 : S * 0.01, 0, Math.PI * 2);
    ctx.fill();
  }
  hand(h * Math.PI / 6, r * 0.45, S * 0.04, fg);
  hand(m * Math.PI / 30, r * 0.66, S * 0.025, fg);
  ctx.fillStyle = '#ff9500';
  ctx.beginPath();
  ctx.arc(r, r, S * 0.03, 0, Math.PI * 2);
  ctx.fill();
}
draw();
setInterval(draw, 1000);
```
### 13.5 电量卡和天气卡
电量卡的完整例子在第 9 章最后，可以直接复制使用。天气卡的读取写法也在第 9 章。想做成和内置组件对齐的正方形卡片，外层按第 2 章的写法包一层。
### 13.6 一周习惯打卡（4×2，存档加可填内容）
可填内容：`habit`（习惯名称，默认 早起）、`color`（打卡颜色，默认 #34c759）。点一下某天就打卡，再点取消，每周一自动重置。
```html
<div class="habit" id="root" data-color="{{color}}">
  <div class="head"><span class="name">{{habit}}</span><span class="total" id="total"></span></div>
  <div class="days" id="days"></div>
</div>
```
```css
.habit {
  width: 100%;
  height: 100%;
  box-sizing: border-box;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  border-radius: 20px;
  background: light-dark(#f7f7f9, #262628);
}
.head { display: flex; flex-direction: row; justify-content: space-between; align-items: center; }
.name { font-size: 16px; font-weight: 800; }
.total { font-size: 12px; opacity: .6; }
.days { display: flex; flex-direction: row; justify-content: space-between; }
.day { display: flex; flex-direction: column; align-items: center; gap: 6px; font-size: 11px; }
.dot { width: 34px; height: 34px; border-radius: 17px; background: light-dark(#00000014, #ffffff1f); }
.dot.on { background: var(--accent); }
```
```js
var root = document.getElementById('root');
root.style.setProperty('--accent', root.dataset.color || '#34c759');
var names = ['一', '二', '三', '四', '五', '六', '日'];
var now = new Date();
var todayIdx = (now.getDay() + 6) % 7;
var monday = new Date(now.getTime() - todayIdx * 86400000);
var weekId = monday.getFullYear() + '-' + (monday.getMonth() + 1) + '-' + monday.getDate();
var done = [false, false, false, false, false, false, false];
var dots = [];
var daysEl = document.getElementById('days');
function render() {
  var total = 0;
  for (var i = 0; i < 7; i++) {
    if (done[i]) {
      dots[i].classList.add('on');
      total += 1;
    } else {
      dots[i].classList.remove('on');
    }
  }
  document.getElementById('total').textContent = '本周 ' + total + ' / 7';
}
names.forEach(function (n, i) {
  var box = document.createElement('div');
  box.classList.add('day');
  var dot = document.createElement('div');
  dot.classList.add('dot');
  var label = document.createElement('div');
  label.textContent = n;
  box.appendChild(dot);
  box.appendChild(label);
  daysEl.appendChild(box);
  dots.push(dot);
  box.onclick = function () {
    done[i] = !done[i];
    render();
    widget.setState('week', weekId);
    widget.setState('done', done);
  };
});
widget.onReady(async function () {
  var saved = await widget.getAllState();
  if (saved.week === weekId && saved.done) done = saved.done;
  render();
});
```

## 14. 让 AI 帮你写
点教程页右上角「复制」，把整份教程发给 AI，再说你想要什么组件，AI 就能照着写。也可以点「导出」把教程存成文件，再发给 AI。也可以直接发下面这段：
```
请帮我写一个「岛屿机」桌面组件，尺寸是 2×2。
要求：
1. 只给我三段内容：网页结构（不要写 html、head、body 标签）、样式、脚本。
2. 不要用 class、Map、Set、正则表达式、svg、表格标签、::before、::after，也不要联网。
3. 需要用户自己换的图片，用 {{图片名}} 占位；需要用户自己填的文字，也用 {{内容名}} 占位。最后列出这些名字和它们的默认内容。
4. {{ }} 在脚本里不会被替换。脚本要读用户填的内容，请先放进元素的 data- 属性，再用 dataset 读。
5. 需要保存的数据用 widget.setState 和 widget.getState，读取放进 widget.onReady 里。
6. 日间和夜间都要好看，颜色用 light-dark(日间值, 夜间值)。
7. 需要读手机电量用 device.getBattery()，读手机型号、剩余空间用 device.getInfo()，读天气用 device.getWeather()，它们直接返回对象，要显示最新的值就放进 setInterval 里反复读。天气第一次没有数据（available 是 false）时要显示「加载中」。
8. 脚本里用到的元素，网页结构里都要写上对应的 id。
9. 如果要做成正方形卡片：桌面格子不是正方形，请用外层 wrap 加 card 的写法，边长取 Math.min(widget.width, widget.height)，贴左上角，圆角取边长的 22%，字号和间距都按边长乘比例来算。
我想要的组件是：（在这里写）
```
想让 AI 直接给你一份能导入的内容，就再加一句「请按第 11 章的导入格式输出」，把它复制下来，在组件库点「导入」，选「从剪贴板导入」。
教程页顶部有搜索框，输入关键字就能列出相关的段落，点一条直接跳到那里。

## 15. 速查
- 只做装饰：写网页结构和样式。
- 要会动、会点：再加脚本。
- 要画图：用 `canvas`。
- 要换图：用图片名称和 `{{名称}}`。
- 要让用户填资料：用可填内容和 `{{名称}}`。
- 要记住东西：用 `widget.setState` 和 `widget.getState`。
- 要读手机电量、型号、剩余空间：用 `device.getBattery()` 和 `device.getInfo()`。
- 要读当地天气：用 `device.getWeather()`，要让用户开定位就调用 `device.requestLocation()`。
- 要做和内置组件对齐的正方形：取 `Math.min(widget.width, widget.height)` 当边长，贴左上角，圆角取边长的 22%。
- 日间夜间两套颜色：用 `light-dark()`。
- 要分享：导出，别人导入。
