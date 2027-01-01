<script setup>
import { ref, onBeforeUnmount } from "vue";
import jsQR from "jsqr";
const emit = defineEmits(["read"]);
const video = ref(),
  error = ref("");
let stream,
  timer,
  closed = false;
function stop() {
  clearInterval(timer);
  stream?.getTracks().forEach((t) => t.stop());
}
function parse(src, w, h) {
  if (!w || !h) return false;
  const c = document.createElement("canvas"),
    ctx = c.getContext("2d");
  const ratio = Math.min(1, 900 / Math.max(w, h));
  c.width = w * ratio;
  c.height = h * ratio;
  ctx.drawImage(src, 0, 0, c.width, c.height);
  const code = jsQR(
    ctx.getImageData(0, 0, c.width, c.height).data,
    c.width,
    c.height,
  );
  if (!code?.data.startsWith("MD27:")) return false;
  emit("read", code.data.slice(5));
  stop();
  error.value = "";
  return true;
}
async function start() {
  stop();
  error.value = "";
  try {
    stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: "environment" },
    });
    if (closed) return stop();
    video.value.srcObject = stream;
    await video.value.play();
    if (!closed)
      timer = setInterval(() => {
        const v = video.value;
        parse(v, v.videoWidth, v.videoHeight);
      }, 250);
  } catch {
    stop();
    error.value = "摄像头不可用，可选择凭证图片或输入核验码";
  }
}
async function file(e) {
  try {
    const img = await createImageBitmap(e.target.files[0]);
    if (!parse(img, img.width, img.height)) throw Error();
    img.close();
  } catch {
    error.value = "无法识别参赛凭证";
  }
}
onBeforeUnmount(() => {
  closed = true;
  stop();
});
</script>
<template>
  <div class="reader">
    <button type="button" @click="start">打开摄像头</button
    ><input
      aria-label="凭证图片"
      type="file"
      accept="image/*"
      @change="file"
    /><video ref="video" playsinline muted></video>
    <p role="alert">{{ error }}</p>
  </div>
</template>
