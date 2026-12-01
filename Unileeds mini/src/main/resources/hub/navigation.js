const menuButton = document.querySelector(".menu-toggle");
const rail = document.querySelector(".rail");

function setMenuOpen(open) {
  menuButton.setAttribute("aria-expanded", String(open));
  rail.classList.toggle("menu-open", open);
}

menuButton.hidden = false;
rail.classList.add("has-menu");
menuButton.addEventListener("click", () => {
  setMenuOpen(menuButton.getAttribute("aria-expanded") === "false");
});
rail.addEventListener("keydown", (event) => {
  if (event.key === "Escape" && rail.classList.contains("menu-open")) {
    setMenuOpen(false);
    menuButton.focus();
  }
});
window.matchMedia("(max-width: 760px)").addEventListener("change", () => setMenuOpen(false));
