<template>
  <div id="app-container">
    <NavBar />
    <main
      class="main-content"
      :class="{ edge: ['Home', 'Login', 'Register'].includes($route.name) }"
    >
      <router-view />
    </main>
    <footer class="site-footer">
      Ncu校集 · {{ demo ? "本地演示" : "校园二手市集" }}
    </footer>
  </div>
</template>

<script setup>
import { demo } from "./session";
import NavBar from "./components/NavBar.vue";
</script>
