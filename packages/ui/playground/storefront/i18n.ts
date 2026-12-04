/*
 * Boutique côté client en anglais (Ouganda, Gambie, Sierra Leone).
 * Prototype : la traduction s'applique au texte affiché, à partir d'un dictionnaire français → anglais.
 * En production, les textes passeront par des clés de traduction (voir docs/TON-ET-LEXIQUE.md).
 */

import { MERCHANT_EN, merchantRules } from "../pages/i18n-merchant"

const norm = (s: string) => s.replace(/[  ]/g, " ").replace(/\s+/g, " ").trim()

/** Produits d'exemple (contenu du commerçant, traduit pour la démonstration). */
const PRODUCTS: Record<string, string> = {
  "Sac cabas en pagne": "Wax-print tote bag",
  "Robe longue en pagne": "Long wax-print dress",
  "Bracelet en perles": "Beaded bracelet",
  "Collier en perles": "Beaded necklace",
  "Boucles d’oreilles en wax": "Wax-print earrings",
  "Beurre de karité pur": "Pure shea butter",
  "Huile de coco vierge": "Virgin coconut oil",
  "Savon noir artisanal": "Handmade black soap",
  "Pochette en pagne": "Wax-print clutch",
  "Foulard en wax": "Wax-print scarf",
  "Chemise en wax": "Wax-print shirt",
  "Panier tressé": "Woven basket",
  "Coussin en bogolan": "Bogolan cushion",
  "Bougie parfumée vétiver": "Vetiver scented candle",
  "Bissap séché": "Dried hibiscus flowers",
  "Miel de karité": "Shea blossom honey",
  "Café Touba": "Touba coffee",
  "Boutique exemple": "Example shop",
  "Produits similaires": "Similar products",
  "Produits vus récemment": "Recently viewed products",
  "Produits en vente flash": "Flash sale products",
  "Nouveautés": "New in",
  "Petits prix": "Small prices",
  "Idées du moment": "Current picks",
  "Mode": "Fashion",
  "Bijoux": "Jewellery",
  "Beauté": "Beauty",
  "Maison": "Home",
  "Épicerie": "Grocery",
}

const EN: Record<string, string> = {
  ...PRODUCTS,
  // Cadre, navigation
  "Accueil": "Home",
  "Boutique": "Shop",
  "Menu": "Menu",
  "Menu principal": "Main menu",
  "Ouvrir le menu": "Open menu",
  "Fermer le menu": "Close menu",
  "Rechercher": "Search",
  "Rechercher dans la boutique": "Search the shop",
  "Rechercher un produit": "Search for a product",
  "Rechercher un produit, une marque…": "Search for a product or brand…",
  "Fermer la recherche": "Close search",
  "Les résultats s’affichent pendant la saisie": "Results appear as you type",
  "Suggestions": "Suggestions",
  "Rayons": "Categories",
  "Rayons de la boutique": "Shop categories",
  "Les rayons": "Categories",
  "Tous les rayons": "All categories",
  "Choisir un rayon": "Choose a category",
  "Tout": "All",
  "Tout voir": "See all",
  "Tous les produits": "All products",
  "Voir tous les produits": "See all products",
  "Promotions": "Offers",
  "Toutes les promotions": "All offers",
  "Panier": "Bag",
  "Panier vide": "Bag is empty",
  "Voir le panier": "View bag",
  "Fermer le panier": "Close bag",
  "Votre panier est vide": "Your bag is empty",
  "Ajoutez un produit depuis sa page, il apparaîtra ici.": "Add a product from its page and it will appear here.",
  "Continuer mes achats": "Continue shopping",
  "Complétez votre panier": "Complete your bag",
  "Ajouter": "Add",
  "Mes favoris": "My favourites",
  "Mon compte": "My account",
  "Se connecter": "Sign in",
  "Fil d’Ariane": "Breadcrumb",
  "Retour": "Back",
  "Retour à la boutique": "Back to the shop",
  "Retour au panier": "Back to bag",
  "Pages de la boutique": "Shop pages",
  "Apparence : clair ou sombre": "Appearance: light or dark",
  "Livraison à": "Delivery to",
  "Livraison offerte dès": "Free delivery from",
  "pour la livraison offerte.": "for free delivery.",
  "Annonces de la boutique": "Shop announcements",
  "Mettre en pause le défilement des annonces": "Pause scrolling announcements",
  "Nouveautés chaque vendredi": "New arrivals every Friday",
  "Échange sous 7 jours": "Exchange within 7 days",
  "Code BIENVENUE10 : −10 % sur la première commande": "Code BIENVENUE10: 10% off your first order",
  "Livraison offerte dès 30 000 FCFA d’achats": "Free delivery on orders from 30,000 FCFA",
  // Pied de page
  "Restez informé": "Stay in the loop",
  "Recevez les nouveautés et les promotions par SMS, deux fois par mois au plus.": "Get new arrivals and offers by SMS, twice a month at most.",
  "S’inscrire": "Sign up",
  "Paiement": "Payment",
  "Aide": "Help",
  "Livraison et retours": "Delivery and returns",
  "Suivre une commande": "Track an order",
  "Contact": "Contact",
  "À propos": "About",
  "Conditions de vente": "Terms of sale",
  "Signaler cette boutique": "Report this shop",
  "Installer sur mon téléphone": "Install on my phone",
  "Boutique créée avec Butiki": "Shop built with Butiki",
  "Aucun moyen de paiement connecté pour l’instant.": "No payment method connected yet.",
  "Vendeur vérifié par Butiki": "Seller verified by Butiki",
  // Accueil
  "Découvrir": "Discover",
  "Collection Harmattan": "Harmattan collection",
  "Des pagnes choisis un à un, cousus à la main en petites séries.": "Wax prints chosen one by one, hand-sewn in small batches.",
  "Le marché, livré chez vous": "The market, delivered to you",
  "Karité, miel, bissap : des produits choisis chez les producteurs.": "Shea, honey, hibiscus: products chosen from the producers.",
  "Fait main, pour la maison": "Handmade, for the home",
  "Le bogolan revient": "Bogolan is back",
  "La mode en wax": "Wax-print fashion",
  "Bannières de la boutique": "Shop banners",
  "Bannière précédente": "Previous banner",
  "Bannière suivante": "Next banner",
  "Mettre en pause le défilement des bannières": "Pause banners",
  "Reprendre le défilement des bannières": "Play banners",
  "Nouvelle collection": "New collection",
  "Les dernières pièces sorties de l’atelier.": "The latest pieces from the workshop.",
  "Coupé et cousu à la main, en petites séries": "Cut and sewn by hand, in small batches",
  "Chaque pagne est choisi au marché, puis l’atelier le transforme en sacs et en vêtements. Aucune pièce n’est produite à l’avance.": "Every wax print is chosen at the market, then the workshop turns it into bags and clothes. Nothing is made in advance.",
  "L’atelier": "The workshop",
  "Mise en avant": "Featured",
  "Les incontournables": "Bestsellers",
  "Vente flash": "Flash sale",
  "Prix réduits, pour peu de temps": "Reduced prices, for a short time",
  "Se termine dans": "Ends in",
  "Arrivages de la semaine": "This week’s arrivals",
  "Offres de la boutique": "Shop offers",
  "Parcourir la boutique": "Browse the shop",
  "Sélection": "Selection",
  "Notre histoire": "Our story",
  "Nous choisissons nos tissus au marché, puis l’atelier les transforme en petites séries. Chaque commande est préparée à la main.": "We choose our fabrics at the market, then the workshop turns them into small batches. Every order is packed by hand.",
  "En savoir plus": "Learn more",
  "Vus récemment": "Recently viewed",
  "Nos engagements": "Our promises",
  "Livraison en 24 à 48 h": "Delivery in 24 to 48 h",
  "Paiement simple": "Easy payment",
  "Moyens de paiement à connecter": "Payment methods to connect",
  "Si la taille ne convient pas": "If the size isn’t right",
  "Une question sur un produit": "A question about a product",
  "Taille, coloris, délai": "Size, colour, timing",
  ": écrivez-nous, nous répondons dans la journée.": ": message us, we reply the same day.",
  "Écrire sur WhatsApp": "Message us on WhatsApp",
  "À ne pas manquer": "Don’t miss",
  "Voir les robes": "See the dresses",
  "Voir les bijoux": "See the jewellery",
  "Voir les coussins": "See the cushions",
  "Les robes de la saison": "This season’s dresses",
  "Bijoux en perles": "Beaded jewellery",
  "Robes, chemises et pochettes": "Dresses, shirts and clutches",
  "Paniers, bougies et coussins de nos ateliers.": "Baskets, candles and cushions from our workshops.",
  "Bogolan, paniers, bougies": "Bogolan, baskets, candles",
  "Bissap, miel, café Touba": "Hibiscus, honey, Touba coffee",
  "Faire mes courses": "Start shopping",
  "J’en profite": "Shop the offer",
  "Avec le code BIENVENUE10, sur toute la boutique.": "With code BIENVENUE10, across the whole shop.",
  "Avec le code BIENVENUE10, sur tous les bijoux et accessoires.": "With code BIENVENUE10, on all jewellery and accessories.",
  "Avec le code BIENVENUE10.": "With code BIENVENUE10.",
  "−10 % sur votre première commande": "10% off your first order",
  "−10 % sur la première commande": "10% off your first order",
  "Sur la première commande, sans minimum d’achat. Un seul code par commande.": "On your first order, no minimum spend. One code per order.",
  "Conditions": "Terms",
  "Jusqu’au": "Until",
  "31 décembre": "31 December",
  "Dès 1 500 FCFA": "From 1,500 FCFA",
  "Dès 3 500 FCFA": "From 3,500 FCFA",
  "À moins de 5 000 FCFA": "Under 5,000 FCFA",
  "Cousu main à Abidjan": "Hand-sewn in Abidjan",
  "Sacs, bijoux et soins faits main à Abidjan.": "Handmade bags, jewellery and skincare from Abidjan.",
  // Cartes produit
  "Nouveau": "New",
  "Épuisé": "Sold out",
  "Plus que": "Only",
  "Ajout rapide": "Quick add",
  "Aperçu": "Preview",
  "Voir tous les détails": "See all details",
  "Choisir": "Choose",
  "2 coloris": "2 colours",
  "Prix avant réduction": "Price before discount",
  "Prix avant réduction :": "Price before discount:",
  // Page produit
  "Photos du produit": "Product photos",
  "Photo précédente": "Previous photo",
  "Photo suivante": "Next photo",
  "Ajouter au panier": "Add to bag",
  "Acheter maintenant": "Buy now",
  "Partager ce produit": "Share this product",
  "Quantité": "Quantity",
  "Taille": "Size",
  "Coloris": "Colour",
  "Guide des tailles": "Size guide",
  "Mesurez-vous près du corps, sans serrer. Entre deux tailles, prenez la plus grande.": "Measure close to the body without pulling tight. Between two sizes, take the larger one.",
  "Mesures du corps en centimètres pour chaque taille": "Body measurements in centimetres for each size",
  "Tour de poitrine": "Chest",
  "Tour de taille": "Waist",
  "Tour de hanches": "Hips",
  "Un doute": "Not sure",
  "? Écrivez-nous sur WhatsApp avec vos mesures, nous vous conseillons.": "? Send us your measurements on WhatsApp and we’ll advise you.",
  "Taxes comprises": "Taxes included",
  ", livraison en plus.": ", delivery extra.",
  "En stock": "In stock",
  "en stock": "in stock",
  "Description": "Description",
  "Caractéristiques": "Details",
  "Matière": "Material",
  "Dimensions": "Dimensions",
  "Entretien": "Care",
  "Fabrication": "Made",
  "Coupe": "Fit",
  "Attache": "Fastening",
  "Diamètre": "Diameter",
  "Livraison": "Delivery",
  "Selon la commune": "Depends on the area",
  "selon la commune.": "depending on the area.",
  "Vous aimerez aussi": "You may also like",
  "Ce produit n’existe pas": "This product doesn’t exist",
  "Il a peut-être été retiré de la boutique.": "It may have been removed from the shop.",
  "Voir les produits": "See products",
  "Bordeaux": "Burgundy",
  "Bleu nuit": "Navy",
  "Bleu canard": "Teal",
  "Vert": "Green",
  "Vert et jaune": "Green and yellow",
  "Pagne": "Wax print",
  "Perles": "Beads",
  "Wax": "Wax print",
  "Karité": "Shea",
  "Bissap": "Hibiscus",
  "Pagne 100 % coton, anses en cuir": "100% cotton wax print, leather handles",
  "Wax 100 % coton": "100% cotton wax print",
  "Wax 100 % coton, rabat en cuir": "100% cotton wax print, leather flap",
  "Perles de verre, fil élastique": "Glass beads, elastic thread",
  "Fibres de rônier": "Palm fibre",
  "Crochet sans nickel": "Nickel-free hook",
  "Lavage à la main, à l’eau froide": "Hand wash, cold water",
  "Droite, longueur cheville": "Straight, ankle length",
  "Torréfié au djar, livré en 24 h.": "Roasted with djar pepper, delivered in 24 h.",
  "Coupes longues, wax 100 % coton, du S au XL.": "Long cuts, 100% cotton wax print, sizes S to XL.",
  "Coussins teints à la boue, motifs peints à la main.": "Mud-dyed cushions, hand-painted patterns.",
  "Boucles d’oreilles légères, tissu wax tendu sur un cercle doré. Crochets sans nickel.": "Light earrings, wax fabric stretched over a gold hoop. Nickel-free hooks.",
  "Robe longue coupe droite à manches courtes, en pagne wax. Ceinture assortie fournie.": "Long straight-cut dress with short sleeves, in wax print. Matching belt included.",
  "Grand sac cabas cousu à la main à Abidjan dans un pagne 100 % coton. Doublure intérieure, poche zippée et anses renforcées en cuir. Il porte facilement un ordinateur portable de 14 pouces ou les courses de la semaine.": "Large tote hand-sewn in Abidjan from 100% cotton wax print. Lined, with a zipped pocket and reinforced leather handles. Easily carries a 14-inch laptop or the week’s shopping.",
  "Échange possible sous 7 jours si la taille ne convient pas, article non porté et avec son étiquette.": "Exchange within 7 days if the size isn’t right, unworn and with its tag.",
  "Les produits de beauté ouverts ne sont ni repris ni échangés.": "Opened beauty products can’t be returned or exchanged.",
  // Photos (textes alternatifs)
  "Sac cabas en pagne vert, motif de cercles jaunes, vu de face": "Green wax-print tote with yellow circles, front view",
  "Le même sac ouvert, avec sa poche intérieure": "The same bag open, showing the inside pocket",
  "Gros plan sur le tissu et la couture de l’anse": "Close-up of the fabric and handle stitching",
  "Le sac dans sa version bleu nuit": "The bag in navy",
  "Les deux coloris côte à côte": "Both colours side by side",
  "Robe longue en pagne bordeaux à motifs jaunes, vue de face": "Burgundy wax-print long dress with yellow pattern, front view",
  "La même robe dans un pagne bleu canard": "The same dress in a teal print",
  "La robe portée avec une ceinture": "The dress worn with a belt",
  "Robe longue en pagne sur un cintre, dans l’atelier": "Long wax-print dress on a hanger in the workshop",
  "Paire de boucles d’oreilles rondes en wax bordeaux, cerclées de doré": "Pair of round burgundy wax earrings with gold hoops",
  "Bracelet de perles colorées posé en cercle": "Colourful beaded bracelet laid in a circle",
  "Collier de perles colorées posé en arc": "Colourful beaded necklace laid in an arc",
  "Pot de beurre de karité avec son étiquette": "Jar of shea butter with its label",
  "Flacon d’huile de coco avec étiquette verte": "Bottle of coconut oil with green label",
  "Pain de savon noir posé à plat": "Bar of black soap lying flat",
  "Pochette en pagne orange à motifs bleus, rabat en cuir": "Orange wax-print clutch with blue pattern, leather flap",
  "Chemise à manches courtes en wax bleu nuit, vue de face": "Navy wax-print short-sleeved shirt, front view",
  "Panier en fibres tressées avec une bande bordeaux et deux anses": "Woven fibre basket with a burgundy band and two handles",
  "Coussin carré en bogolan brun à motifs blancs": "Square brown bogolan cushion with white patterns",
  "Bougie dans un verre vert sombre, étiquette Vétiver, flamme allumée": "Candle in a dark green glass, Vetiver label, lit",
  "Sachet kraft de fleurs de bissap séchées, quelques fleurs posées à côté": "Kraft bag of dried hibiscus flowers, a few flowers beside it",
  "Pot de miel ambré avec couvercle sombre": "Jar of amber honey with a dark lid",
  "Sachet noir de café Touba moulu, grains posés à côté": "Black bag of ground Touba coffee, beans beside it",
  "Café Touba fraîchement moulu": "Freshly ground Touba coffee",
  "Un coussin en bogolan et un sac en pagne posés sur des socles": "A bogolan cushion and a wax-print bag on plinths",
  // Rayon
  "Filtrer et trier": "Filter and sort",
  "Filtres": "Filters",
  "Trier par": "Sort by",
  "Prix": "Price",
  "Tous les prix": "All prices",
  "Moins de 5 000 FCFA": "Under 5,000 FCFA",
  "De 5 000 à 15 000 FCFA": "5,000 to 15,000 FCFA",
  "Plus de 15 000 FCFA": "Over 15,000 FCFA",
  "En promotion": "On offer",
  "Disponibles uniquement": "In stock only",
  "Effacer les filtres": "Clear filters",
  // Favoris
  "Gardez ici les produits qui vous plaisent pour les retrouver plus tard.": "Keep the products you like here to find them later.",
  "Touchez le cœur sur un produit pour l’ajouter à vos favoris.": "Tap the heart on a product to add it to your favourites.",
  // Commande
  "Étapes": "Steps",
  "Étapes de la commande": "Checkout steps",
  "(terminé)": "(done)",
  "(étape en cours)": "(current step)",
  "Articles": "Items",
  "Récapitulatif": "Summary",
  "Récapitulatif de la commande": "Order summary",
  "Sous-total": "Subtotal",
  "Total": "Total",
  "Code promo": "Promo code",
  "Appliquer": "Apply",
  "Commander": "Check out",
  "Continuer vers le paiement": "Continue to payment",
  "Paiement à l’étape suivante": "Payment at the next step",
  "À l’étape suivante": "At the next step",
  "Vos coordonnées": "Your details",
  "Nom et prénom": "Full name",
  "Téléphone": "Phone",
  "Pour la confirmation par SMS et l’appel du livreur.": "For the SMS confirmation and the rider’s call.",
  "Mode de réception": "How you receive it",
  "Livraison à domicile": "Home delivery",
  "Retrait à la boutique": "Pick up at the shop",
  "Gratuit": "Free",
  "Selon votre commune": "Depends on your area",
  "Commune": "Area",
  "Quartier": "Neighbourhood",
  "Repère": "Landmark",
  "Ex. : Riviera 2": "e.g. Kololo",
  "Ex. : portail bleu, en face de la pharmacie": "e.g. blue gate, opposite the pharmacy",
  "Facultatif. Aide le livreur à trouver votre porte.": "Optional. Helps the rider find your door.",
  "Choisissez votre commune.": "Choose your area.",
  "Indiquez votre quartier.": "Enter your neighbourhood.",
  "Indiquez votre nom, pour que le livreur vous trouve.": "Enter your name so the rider can find you.",
  "Votre commune n’est pas dans la liste": "Your area isn’t listed",
  "? Choisissez le retrait ou contactez la boutique.": "? Choose pick-up or contact the shop.",
  "La boutique vous appellera avant la livraison.": "The shop will call you before delivery.",
  "Pas besoin de compte": "No account needed",
  ": vous pouvez commander en invité.": ": you can check out as a guest.",
  "Commander en invité": "Check out as a guest",
  "J’ai déjà un compte": "I already have an account",
  "Modifier": "Edit",
  "Paiement à la livraison": "Cash on delivery",
  ": vous ne payez rien maintenant.": ": you pay nothing now.",
  "Paiement confirmé": "Payment confirmed",
  "Commande reçue": "Order received",
  "En préparation": "Being prepared",
  "Expédiée": "Shipped",
  "Livrée": "Delivered",
  "Suivi de commande": "Order tracking",
  "Confirmation": "Confirmation",
  "Commande n°": "Order no.",
  "Réessayer": "Try again",
  "Wave indisponible": "Wave unavailable",
  "Comme si Wave ne répondait plus": "As if Wave stopped responding",
  // Compte
  "Retrouvez vos commandes et vos adresses. Pas de mot de passe : un code par SMS suffit.": "Find your orders and addresses. No password: a code by SMS is enough.",
  "Vous recevrez un code par SMS.": "You’ll receive a code by SMS.",
  "Recevoir le code": "Get the code",
  "Votre code": "Your code",
  "Pas envie de créer un compte": "Rather not create an account",
  // Pages
  "Adresse": "Address",
  "Horaires": "Opening hours",
  "Du lundi au samedi, de 9 h à 19 h": "Monday to Saturday, 9 am to 7 pm",
  "Du lundi au samedi, de 9 h à 19 h.": "Monday to Saturday, 9 am to 7 pm.",
  "Appeler la boutique": "Call the shop",
  "Échanges et retours": "Exchanges and returns",
  "Le livreur vous appelle avant de passer. Gardez votre téléphone à portée de main.": "The rider calls before coming. Keep your phone nearby.",
  "Contactez-nous avant de revenir à la boutique, nous préparons l’échange.": "Contact us before coming back to the shop so we can prepare the exchange.",
  "ouvre bientôt": "opens soon",
  "La boutique se prépare. Revenez dans quelques jours, ou contactez-la directement.": "The shop is getting ready. Come back in a few days, or contact it directly.",
  "Texte d’exemple. Le commerçant écrit cette page dans «": "Example text. The seller writes this page in “",
  "», avec ses propres mots et ses photos.": "”, in their own words and photos.",
  "Conditions d’exemple. Le commerçant les écrit dans «": "Example terms. The seller writes them in “",
  // Conditions de vente
  "Qui vend, à quel prix, comment commander et ce qui se passe ensuite.": "Who sells, at what price, how to order and what happens next.",
  "Le vendeur": "The seller",
  "Les prix": "Prices",
  "Comment commander": "How to order",
  "Le paiement": "Payment",
  "Livraison, échange et responsabilité": "Delivery, exchange and responsibility",
  "Codes promo en cours": "Current promo codes",
  "Vos données et nos messages": "Your data and our messages",
  "Un problème ?": "A problem?",
  "Les prix sont indiqués en": "Prices are shown in",
  "taxes comprises": "taxes included",
  "La livraison n’est pas comprise dans le prix des articles": "Delivery isn’t included in item prices",
  ": ses frais dépendent de la commune et s’affichent avant la confirmation.": ": the fee depends on your area and is shown before you confirm.",
  "Vous ajoutez des articles au panier. Vous pouvez changer les quantités ou retirer un article à tout moment.": "You add items to your bag. You can change quantities or remove an item at any time.",
  "Vous indiquez votre nom, votre téléphone et l’adresse de livraison, ou le retrait à la boutique.": "You enter your name, phone and delivery address, or choose pick-up.",
  "Vous voyez le récapitulatif complet": "You see the full summary",
  ": articles, frais de livraison, remise et total. Vous pouvez encore tout corriger avec «": ": items, delivery fee, discount and total. You can still correct everything with “",
  "Vous confirmez en payant, ou en choisissant le paiement à la livraison. La commande est alors passée.": "You confirm by paying, or by choosing cash on delivery. The order is then placed.",
  "Dès la commande reçue, un accusé de réception vous est envoyé par SMS, avec le numéro de commande et le lien de suivi.": "As soon as the order is received, a confirmation is sent to you by SMS with the order number and tracking link.",
  "La boutique est en français. Aucun compte n’est nécessaire pour commander.": "The shop is in English. No account is needed to order.",
  "L’argent va directement au vendeur. Personne, ni la boutique ni Butiki, ne vous demandera votre code secret Wave ni le code reçu par SMS.": "The money goes straight to the seller. Nobody, neither the shop nor Butiki, will ever ask for your Wave PIN or the code you received by SMS.",
  "Les articles sont réservés 15": "Items are reserved for 15",
  "minutes pendant un paiement en ligne. Si le paiement échoue, la commande n’est pas validée et rien n’est prélevé.": "minutes during an online payment. If the payment fails, the order isn’t placed and nothing is charged.",
  "Le vendeur est responsable de la bonne exécution de votre commande, y compris lorsqu’il fait appel à un livreur. Échange possible sous 7": "The seller is responsible for fulfilling your order, including when using a rider. Exchange possible within 7",
  "jours si la taille ne convient pas, selon": "days if the size isn’t right, under",
  "les conditions de livraison et de retour": "the delivery and returns policy",
  "Votre nom, votre téléphone et votre adresse servent seulement à préparer et livrer votre commande.": "Your name, phone and address are used only to prepare and deliver your order.",
  "Vous ne recevez des offres par SMS que si vous l’avez accepté. Répondez STOP pour ne plus en recevoir, sans frais autres que l’envoi.": "You only receive SMS offers if you agreed to it. Reply STOP to unsubscribe at no cost beyond the message.",
  "Votre commande et son accusé de réception sont conservés dix ans, sans modification possible, et restent consultables avec votre lien de suivi.": "Your order and its confirmation are kept for ten years, unchanged, and remain available through your tracking link.",
  "Contactez d’abord": "First contact",
  ". Si le problème n’est pas réglé, vous pouvez": ". If the problem isn’t solved, you can",
  "signaler la boutique à Butiki": "report the shop to Butiki",
  "vend en son propre nom. Butiki fournit seulement l’outil de la boutique et n’est pas le vendeur.": "sells in its own name. Butiki only provides the shop software and is not the seller.",
  ": le vendeur n’a pas encore rempli ses informations légales (Paramètres, Informations légales). La boutique ne peut pas être publiée sans elles.": ": the seller hasn’t filled in their legal details yet. The shop can’t be published without them.",
  "Le droit ivoirien s’applique dès que le vendeur ou l’acheteur est établi en Côte d’Ivoire.": "Ivorian law applies whenever the seller or buyer is based in Côte d’Ivoire.",
  ". Un seul code par commande.": ". One code per order.",
  ", dans la limite de 50 utilisations": ", limited to 50 uses",
  ", dès 15 000 FCFA d’achats": ", from 15,000 FCFA spend",
  ", jusqu’au 31 déc. 2026": ", until 31 Dec 2026",
  "2 000 FCFA de remise": "2,000 FCFA off",
  "−10 % sur les articles": "10% off items",
  "Retrait gratuit à la boutique,": "Free pick-up at the shop,",
  "Offerte dès": "Free from",
  "d’achats.": "spend.",
  ", sous": ", within",
  // Signaler
  "Votre message va à l’équipe de Butiki, la plateforme qui héberge": "Your message goes to the Butiki team, the platform that hosts",
  ", et pas à la boutique.": ", not to the shop.",
  "Quel est le problème": "What’s the problem",
  "J’ai payé mais je n’ai rien reçu": "I paid but received nothing",
  "Le produit reçu est très différent ou contrefait": "The product is very different or counterfeit",
  "La boutique se fait passer pour une autre marque ou personne": "The shop is impersonating another brand or person",
  "Elle vend des produits interdits": "It sells prohibited products",
  "Autre problème": "Other problem",
  "Numéro de commande (facultatif)": "Order number (optional)",
  "Votre numéro, pour vous répondre": "Your number, so we can reply",
  "Ce qui s’est passé": "What happened",
  "Dates, montants, échanges avec le vendeur. Ne donnez jamais vos codes Wave.": "Dates, amounts, messages with the seller. Never share your Wave codes.",
  "Envoyer le signalement": "Send report",
  // Erreurs
  "Cette page n’existe plus": "This page no longer exists",
  "Le produit a peut-être été retiré, ou le lien est incomplet. Cherchez ce qui vous plaisait": "The product may have been removed, or the link is incomplete. Search for what you liked",
  "Sac, robe, karité…": "Bag, dress, shea…",
  "Nos idées du moment": "Our current picks",
  "revient très vite": "will be back very soon",
  "La boutique est momentanément indisponible. Vos commandes en cours ne sont pas touchées et vos paiements sont en sécurité.": "The shop is temporarily unavailable. Your current orders aren’t affected and your payments are safe.",
  // Aperçu commerçant (prototype)
  "Aperçu pour le commerçant": "Seller preview",
  "Administration": "Admin",
  "Ce que voient vos clients": "What your customers see",
  ", avec des données d’exemple": ", with example data",
  "du modèle": "of the template",
  "Simuler": "Simulate",
  "Réglages du prototype": "Prototype settings",
  "Pour voir la boutique dans chaque situation. Vos clients ne voient pas ce menu.": "To see the shop in every situation. Your customers don’t see this menu.",
  "Modèle de boutique": "Shop template",
  "Langue de la boutique": "Shop language",
  "Boutique publiée": "Shop published",
  "Wave connecté": "Wave connected",
  "Carte connectée": "Card connected",
  "Identité du vendeur vérifiée": "Seller identity verified",
  "Affiche « Vendeur vérifié par Butiki »": "Shows “Seller verified by Butiki”",
  "Élégance": "Élégance",
  "Marché": "Marché",
  "Galerie": "Galerie",
  "Articles ajoutés et total": "Items added and total",
  "Aucun moyen de paiement n’est encore connecté.": "No payment method is connected yet.",
  "Aucun moyen de paiement n’est encore connecté. Utilisez « Simuler » en haut de la page pour en connecter un.": "No payment method is connected yet. Use “Simulate” at the top of the page to connect one.",
  "Aucun paiement en cours": "No payment in progress",
  "Bracelet élastique en perles de verre, assemblé à la main. Taille unique, s’adapte à la plupart des poignets.": "Stretch bracelet in glass beads, assembled by hand. One size, fits most wrists.",
  "Commander pour": "Check out for",
  "Conditions complètes": "Full terms",
  "Voir": "View",
  "Voir la boutique": "View the shop",
  "Unique (16 à 19 cm)": "One size (16 to 19 cm)",
  "en 24 à 48": "in 24 to 48",
  "h, dès": "h, from",
  "jours si la taille ne convient pas.": "days if the size isn’t right.",
  "Échange possible sous 7": "Exchange possible within 7",
  "fabrique à Abidjan des sacs, bijoux et accessoires en pagne, cousus à la main en petites séries.": "makes wax-print bags, jewellery and accessories, hand-sewn in small batches.",
  "Art. 14, 15 et 40": "Art. 14, 15 and 40",
  "Art. 21 et 22": "Art. 21 and 22",
  "Kampala centre": "Central Kampala",
  "Kampala sud et ouest": "Kampala south and west",
  // Unités
  "pièces": "pieces",
  "produit": "product",
  "j": "d",
  "min": "min",
}

const MONEY = "([\\d\\s.,]+ ?[A-Z]{3,4})"
const RULES: Array<[RegExp, (...m: string[]) => string]> = [
  [new RegExp(`^, dès ${MONEY} d’achats$`), (_, a) => `, from ${a} spend`],
  [new RegExp(`^${MONEY} de remise$`), (_, a) => `${a} off`],
  [new RegExp(`^De ([\\d\\s]+) à ${MONEY}$`), (_, a, b) => `${a} to ${b}`],
  [new RegExp(`^Dès ${MONEY}$`), (_, a) => `From ${a}`],
  [new RegExp(`^(?:À )?[Mm]oins de ${MONEY}$`), (_, a) => `Under ${a}`],
  [new RegExp(`^Plus de ${MONEY}$`), (_, a) => `Over ${a}`],
  [new RegExp(`^Livraison offerte dès ${MONEY} d’achats\\.?$`), (_, a) => `Free delivery on orders from ${a}`],
  [/^Le numéro doit avoir (\d+) chiffres, par exemple (.+)\.$/, (_, n, e) => `The number must have ${n} digits, for example ${e}.`],
  [/^Le droit applicable est celui du pays du vendeur \((.+)\), à confirmer avec un juriste\.$/, (_, c) => `The law of the seller’s country (${c}) applies.`],
  [/^(.+) \((.+)\) : (.+), sous (.+)\.$/, (_, z, a, f, d) => `${tr(z!)} (${a}): ${f}, within ${tr(d!)}.`],
  [/^(\d+) à (\d+) h$/, (_, a, b) => `${a} to ${b} h`],
  [/^Ajouter (.+) au panier$/, (_, p) => `Add ${tr(p!)} to bag`],
  [/^Ajouter (.+) aux favoris$/, (_, p) => `Add ${tr(p!)} to favourites`],
  [/^Retirer (.+) des favoris$/, (_, p) => `Remove ${tr(p!)} from favourites`],
  [/^Retirer (.+) du panier$/, (_, p) => `Remove ${tr(p!)} from bag`],
  [/^Aperçu rapide de (.+)$/, (_, p) => `Quick view of ${tr(p!)}`],
  [/^Choisir les options de (.+)$/, (_, p) => `Choose options for ${tr(p!)}`],
  [/^Quantité de (.+)$/, (_, p) => `Quantity of ${tr(p!)}`],
  [/^Défiler (.+) vers la droite$/, (_, p) => `Scroll ${tr(p!)} right`],
  [/^Défiler (.+) vers la gauche$/, (_, p) => `Scroll ${tr(p!)} left`],
  [/^Agrandir la photo (\d+) : (.+)$/, (_, n, a) => `Enlarge photo ${n}: ${tr(a!)}`],
  [/^Afficher la photo (\d+)$/, (_, n) => `Show photo ${n}`],
  [/^Photo (\d+) sur (\d+)\. Flèches gauche et droite pour changer\.$/, (_, a, b) => `Photo ${a} of ${b}. Use left and right arrows to change.`],
  [/^Bannière (\d+) sur (\d+)$/, (_, a, b) => `Banner ${a} of ${b}`],
  [/^(\d+) sur (\d+)$/, (_, a, b) => `${a} of ${b}`],
  [/^Favoris : (\d+)$/, (_, n) => `Favourites: ${n}`],
  [/^Panier : (\d+) articles?, (.+)$/, (_, n, t) => `Bag: ${n} item${n === "1" ? "" : "s"}, ${t}`],
  [/^(\d+) produits?$/, (_, n) => `${n} product${n === "1" ? "" : "s"}`],
  [/^(\d+) articles?$/, (_, n) => `${n} item${n === "1" ? "" : "s"}`],
  [/^Articles \($/, () => "Items ("],
  [/^Tout le rayon (.+)$/, (_, c) => `All ${tr(c!).toLowerCase()}`],
  [/^Aujourd’hui, (.+)$/, (_, t) => `Today, ${t}`],
  [/^(\d+) jours, (\d+) heures et (\d+) minutes$/, (_, d, h, m) => `${d} days, ${h} hours and ${m} minutes`],
  [/^S, (.+)$/, (_, c) => `S, ${tr(c!)}`],
  [/^(.+) : (.+) FCFA, sous (.+)\.$/, (_, z, f, d) => `${z}: ${f} FCFA, within ${d}.`],
  [/^Gratuit, (.+)\.$/, (_, a) => `Free, ${a}.`],
  [/^Livrer à (.+)$/, (_, c) => `Deliver to ${c}`],
  [/^Livraison offerte dès (.+) d’achats\.?$/, (_, a) => `Free delivery from ${a}`],
  [/^Offerte dès (.+) d’achats\.$/, (_, a) => `Free from ${a} spend.`],
  [/^Offerte dès (.+)$/, (_, a) => `Free from ${a}`],
  [/^Commander pour (.+)$/, (_, a) => `Check out, ${a}`],
  [/^Payer (.+)$/, (_, a) => `Pay ${a}`],
  [/^Plus que (\d+)$/, (_, n) => `Only ${n} left`],
  [/^(\d+) en stock$/, (_, n) => `${n} in stock`],
]

function tr(raw: string): string {
  const k = norm(raw)
  if (!k) return raw
  const hit = EN[k] ?? EN[k.replace(/’/g, "'")]
  if (hit !== undefined) return hit
  for (const [re, f] of RULES) {
    const m = k.match(re)
    if (m) return f(...(m as unknown as string[]))
  }
  return raw
}

/** Espace commerçant : son dictionnaire d'abord, puis celui de la boutique (produits, libellés communs). */
const M_RULES = merchantRules((s) => trMerchant(s))
function trMerchant(raw: string): string {
  const k = norm(raw)
  if (!k) return raw
  const hit = MERCHANT_EN[k] ?? MERCHANT_EN[k.replace(/’/g, "'")]
  if (hit !== undefined) return hit
  for (const [re, f] of M_RULES) {
    const m = k.match(re)
    if (m) return f(...(m as unknown as string[]))
  }
  return tr(raw)
}

export type Scope = "store" | "merchant"

/** Traduit une chaîne en gardant ses espaces de début et de fin. */
export function translate(s: string, scope: Scope = "store"): string {
  const lead = s.match(/^\s*/)?.[0] ?? ""
  const trail = s.match(/\s*$/)?.[0] ?? ""
  const out = scope === "merchant" ? trMerchant(s) : tr(s)
  if (out === s) return s
  // Pas d'espace avant « : ; ? ! » en anglais (l'espace insécable française reste dans le nœud voisin).
  return (/^[:;?!]/.test(out) ? lead.replace(/[\u00a0\u202f]/g, "") : lead) + out + trail
}

const ATTRS = ["aria-label", "placeholder", "title", "alt"] as const
const seen = new WeakMap<Node, string>()
const missing = new Set<string>()

/** Hors de l'espace commerçant : la boutique (.sf, sa propre langue) et le texte brut des SMS. */
const MERCHANT_SKIP = "style,script,.sf,[data-sms],[data-no-translate]"

function translateTree(root: Node, scope: Scope = "store") {
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT)
  let n: Node | null = root
  while (n) {
    if (n.nodeType === Node.TEXT_NODE) {
      // Typographie anglaise : pas d'espace avant « : ; ? ! » (l'espace insécable française est souvent un nœud à part).
      if (/^[\u00a0\u202f]$/.test(n.nodeValue ?? "") && /^[:;?!]/.test(n.nextSibling?.textContent ?? "") && !n.parentElement?.closest(scope === "merchant" ? MERCHANT_SKIP : "style,script")) n.nodeValue = ""
      if (/^[\u00a0\u202f][:;?!]/.test(n.nodeValue ?? "") && !n.parentElement?.closest(scope === "merchant" ? MERCHANT_SKIP : "style,script")) n.nodeValue = (n.nodeValue ?? "").slice(1)
      const v = n.nodeValue ?? ""
      if (/[A-Za-zÀ-ÿ]/.test(v) && seen.get(n) !== v && !(n.parentElement?.closest(scope === "merchant" ? MERCHANT_SKIP : "style,script"))) {
        let t = translate(v, scope)
        // Guillemets anglais collés au texte : « Conditions » → “Terms”.
        if (t !== v) {
          if (/[“«]$/.test(n.previousSibling?.textContent ?? "")) t = t.replace(/^[\u00a0\u202f ]+/, "")
          if (/^[”»]/.test(n.nextSibling?.textContent ?? "")) t = t.replace(/[\u00a0\u202f ]+$/, "")
          n.nodeValue = t
        }
        else missing.add(norm(v))
        seen.set(n, n.nodeValue ?? "")
      }
    } else if (n instanceof Element && !(scope === "merchant" && n.closest(MERCHANT_SKIP))) {
      for (const a of ATTRS) {
        const v = n.getAttribute(a)
        if (v && /[A-Za-zÀ-ÿ]/.test(v)) {
          const t = translate(v, scope)
          if (t !== v) n.setAttribute(a, t)
        }
      }
    }
    n = walker.nextNode()
  }
}

/** Active la traduction anglaise de la boutique (et de ses panneaux) tant que `on` est vrai. */
export function startTranslation(): () => void {
  const inStore = (node: Node) => {
    const el = node instanceof Element ? node : node.parentElement
    return !!el && (!!el.closest(".sf") || (document.body.classList.contains("store-theme") && !!el.closest("[role=dialog],[data-slot=sheet-content],[data-sonner-toaster],[data-slot=popover-content],[data-slot=select-content],[data-slot=dropdown-menu-content]")))
  }
  document.documentElement.lang = "en"
  document.querySelectorAll(".sf").forEach((r) => translateTree(r))
  const mo = new MutationObserver((list) => {
    for (const m of list) {
      if (m.type === "characterData") {
        if (inStore(m.target)) translateTree(m.target)
      } else if (m.type === "attributes") {
        if (m.target instanceof Element && inStore(m.target)) translateTree(m.target)
      } else {
        m.addedNodes.forEach((a) => inStore(a) && translateTree(a))
        if (inStore(m.target)) m.addedNodes.forEach((a) => translateTree(a))
      }
    }
  })
  mo.observe(document.body, { subtree: true, childList: true, characterData: true, attributes: true, attributeFilter: [...ATTRS] })
  ;(window as unknown as { __missing: () => string[] }).__missing = () => [...missing].sort()
  return () => {
    mo.disconnect()
    document.documentElement.lang = "fr"
  }
}

/** Espace commerçant en anglais : tout le document sauf la boutique (.sf) et les SMS. */
export function startMerchantTranslation(): () => void {
  const prev = document.documentElement.lang
  document.documentElement.lang = "en"
  translateTree(document.body, "merchant")
  const mo = new MutationObserver((list) => {
    for (const m of list) {
      if (m.type === "childList") m.addedNodes.forEach((a) => translateTree(a, "merchant"))
      else translateTree(m.target, "merchant")
    }
  })
  mo.observe(document.body, { subtree: true, childList: true, characterData: true, attributes: true, attributeFilter: [...ATTRS] })
  ;(window as unknown as { __missing: () => string[] }).__missing = () => [...missing].sort()
  return () => {
    mo.disconnect()
    document.documentElement.lang = prev === "en" ? "fr" : prev
  }
}
