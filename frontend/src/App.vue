<script setup>
import Admin from "./Admin.vue";
import Player from "./Player.vue";
const admin = location.pathname === "/admin.html";
</script>
<template><Admin v-if="admin" /><Player v-else /></template>
