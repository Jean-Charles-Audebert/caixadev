/**
 * Organisation servie par cette instance : identité, pupitres, matériel lumière, types de réparation
 * et paramètres du jeu de démonstration. Tout ce qui est propre à un ensemble vit ici, pas dans le code.
 *
 * Choix de l'organisation :
 *  - ORG_CONFIG_FILE : fichier JSON complet (même forme que les préréglages ci-dessous) ;
 *  - sinon ORG_PRESET : nom d'un préréglage (par défaut « batucada-exemplo », la démo publique).
 */
const fs = require("fs");

// Questionnaires lumière réutilisables
const LIGHT_CHECK_SIMPLE = [
  { key: "batterie_chargee", label: "La batterie est-elle chargée ?" },
  { key: "cable_ok", label: "Le câble est-il en bon état ?" },
];
const LIGHT_CHECK_FULL = [
  { key: "batterie_chargee", label: "La batterie est-elle chargée ?" },
  { key: "cable_module_led_ok", label: "Le câble module > LED est-il en bon état ?" },
  { key: "cable_batterie_module_ok", label: "Le câble batterie > module est-il en bon état ?" },
  { key: "panne_autre_batterie", label: "La panne est-elle toujours présente avec une autre batterie ?" },
  { key: "panne_autre_module", label: "La panne est-elle toujours présente avec un autre module ?" },
  { key: "panne_autre_cable", label: "La panne est-elle toujours présente avec un autre câble batterie > module ?" },
];
const KIT_SIMPLE = ["batterie", "cable_batterie_module"];
const KIT_FULL = ["batterie", "module_commande", "cable_batterie_module", "cable_module_led"];

const PRESETS = {
  // Démo publique : batucada fictive
  "batucada-exemplo": {
    name: "Batucada Exemplo",
    shortName: "Exemplo",
    description: "L'espace des membres de la Batucada Exemplo",
    theme: { primary: "#0f766e", primaryDark: "#115e59", background: "#f1f5f4", line: "#d7e2df" },
    sectionLabel: { singular: "Pupitre", plural: "Pupitres" },
    instrumentCodeExample: "CX-09, RP-perso01…",
    sections: [
      { key: "surdo1", label: "Surdo 1", prefix: "S1" },
      { key: "surdo2", label: "Surdo 2", prefix: "S2" },
      { key: "surdo3", label: "Surdo 3", prefix: "S3" },
      { key: "caixa", label: "Caixa", prefix: "CX" },
      { key: "repique", label: "Repique", prefix: "RP" },
      { key: "tamborim", label: "Tamborim", prefix: "TB" },
      { key: "agogo", label: "Agogô", prefix: "AG" },
    ],
    repairTypes: [
      { key: "peau", label: "Changer la peau", icon: "🥁" },
      { key: "lumieres", label: "Problème de lumières", icon: "💡", lightsOnly: true },
      { key: "autre", label: "Autre problème", icon: "🛠️" },
    ],
    lights: {
      enabled: true,
      types: [
        { key: "batterie", label: "Batterie", prefix: "BAT" },
        { key: "module_commande", label: "Module de commande", prefix: "MOD" },
        { key: "cable_batterie_module", label: "Câble batterie > module", prefix: "CBM" },
        { key: "cable_module_led", label: "Câble module > LED", prefix: "CML" },
      ],
      // Kit prêté selon le pupitre ; un pupitre absent n'a pas de lumières
      kits: { surdo1: KIT_SIMPLE, surdo2: KIT_SIMPLE, surdo3: KIT_SIMPLE, caixa: KIT_FULL, repique: KIT_FULL },
      checklists: {
        surdo1: LIGHT_CHECK_SIMPLE,
        surdo2: LIGHT_CHECK_SIMPLE,
        surdo3: LIGHT_CHECK_SIMPLE,
        caixa: LIGHT_CHECK_FULL,
        repique: LIGHT_CHECK_FULL,
      },
    },
    demo: {
      // Parc fictif : nombre d'instruments, poids moyen (kg), part avec lumière
      parc: [
        { section: "surdo1", count: 8, weight: 9.5, light: 1 },
        { section: "surdo2", count: 8, weight: 8.5, light: 1 },
        { section: "surdo3", count: 6, weight: 7.5, light: 1 },
        { section: "caixa", count: 20, weight: 3.2, light: 0.6 },
        { section: "repique", count: 13, weight: 2.4, light: 0.5 },
        { section: "tamborim", count: 12, weight: 0.4, light: 0 },
        { section: "agogo", count: 7, weight: 0.8, light: 0 },
      ],
      personal: [
        ["CX-perso01", "caixa"],
        ["RP-perso01", "repique"],
        ["TB-perso01", "tamborim"],
      ],
      // Répartition des membres actifs par pupitre (les derniers restent sans instrument)
      distribution: ["surdo1", "surdo2", "surdo3", "caixa", "caixa", "caixa", "repique", "repique", "tamborim", "tamborim", "agogo"],
      // Pupitre de l'instrument principal des profils de démonstration
      personaSections: {
        membre: "caixa",
        meneur: "repique",
        elu_instru: "surdo1",
        suppleant_instru: "surdo2",
        elu_tresorerie: "tamborim",
        elu_costume: "caixa",
        elu_tour: "repique",
        bureau: "caixa",
        admin_site: "agogo",
      },
      // Second instrument joué par quelques membres
      secondSections: ["caixa", "tamborim"],
    },
  },
};

const DEFAULT_PRESET = "batucada-exemplo";

const validate = (org) => {
  const keys = new Set();
  const prefixes = new Set();
  if (!org.name || !org.shortName) throw new Error("Organisation : name et shortName obligatoires");
  if (!Array.isArray(org.sections) || !org.sections.length) throw new Error("Organisation : au moins un pupitre");
  for (const s of org.sections) {
    if (!/^[a-z0-9_]{1,30}$/.test(s.key)) throw new Error(`Organisation : clé de pupitre invalide « ${s.key} »`);
    if (keys.has(s.key) || prefixes.has(s.prefix)) throw new Error(`Organisation : pupitre en double « ${s.key} »`);
    keys.add(s.key);
    prefixes.add(s.prefix);
  }
  for (const k of Object.keys(org.lights?.kits || {})) {
    if (!keys.has(k)) throw new Error(`Organisation : kit lumière pour un pupitre inconnu « ${k} »`);
  }
  return org;
};

const loadOrganisation = () => {
  if (process.env.ORG_CONFIG_FILE) {
    return validate(JSON.parse(fs.readFileSync(process.env.ORG_CONFIG_FILE, "utf8")));
  }
  const name = process.env.ORG_PRESET || DEFAULT_PRESET;
  if (!PRESETS[name]) throw new Error(`Préréglage d'organisation inconnu : ${name}`);
  return validate(PRESETS[name]);
};

const organisation = Object.freeze(loadOrganisation());
const lightsEnabled = Boolean(organisation.lights?.enabled);

// Types de réparation disponibles (le type « lumières » disparaît sans module lumière)
const repairTypes = organisation.repairTypes.filter((t) => lightsEnabled || !t.lightsOnly);

// Configuration publique, servie au navigateur (aucun secret)
const publicOrganisation = () => ({
  name: organisation.name,
  shortName: organisation.shortName,
  description: organisation.description,
  theme: organisation.theme,
  sectionLabel: organisation.sectionLabel,
  sections: organisation.sections,
  instrumentCodeExample: organisation.instrumentCodeExample,
  repairTypes,
  lights: { enabled: lightsEnabled, sections: Object.keys(organisation.lights?.kits || {}) },
});

module.exports = { organisation, lightsEnabled, repairTypes, publicOrganisation };
