<!-- 知华科技（上海如静知华信息科技有限公司） · https://www.zhuatech.cn/ · 商业授权微信 zhuatech / zhuatech2 -->
<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': [
        '成功',
        '启用',
        '已签到',
        '已完赛',
        '已缴费',
        '已发布',
      ].includes(text),
      warn: ['退款中', '候补', '待缴费', '待录分'].includes(text),
      live: ['开放', '已抽签'].includes(text),
      'record-status--error': ['失败', '拒绝', '已退款'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text || "—" }}</span
  >
</template>
