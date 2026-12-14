using System;
using UnityEngine;
using UnityEngine.Purchasing;

public class InAppManager : MonoBehaviour, IStoreListener
{
	private Ui_Manager uimanager;

	private static IStoreController m_StoreController;

	private static IExtensionProvider m_StoreExtensionProvider;

	private static string productID_noAds = "noads";

	private static string productID_unlockAll = "unlockall";

	private static string productID_unlockAllClassic = "unlockallclassic";

	private static string productID_unlockAllModels = "unlockallmodels";

	private static string productID_unlockAllHats = "unlockallhats";

	private static string productID_unlockAll_offer = "unlockall_offer";

	private static string productID_gempack_1200 = "gempack_1200";

	private static string productID_gempack_3000 = "gempack_3000";

	private static string productID_gempack_8000 = "gempack_8000";

	private static string productID_maxStats = "productID_maxStats";

	private static string SKU_GOOGLE_NOADS = "com.rappidstudios.tankwar.noads";

	private static string SKU_APPLE_NOADS = "com.rappidstudios.tankwar.noads";

	private static string SKU_GOOGLE_UNLOCKALL = "com.rappidstudios.tankwar.unlockall";

	private static string SKU_APPLE_UNLOCKALL = "com.rappidstudios.tankwar.unlockall";

	private static string SKU_GOOGLE_UNLOCKALL_CLASSIC = "com.rappidstudios.tankwar.unlockallclassic";

	private static string SKU_APPLE_UNLOCKALL_CLASSIC = "com.rappidstudios.tankwar.unlockallclassic";

	private static string SKU_GOOGLE_UNLOCKALL_MODELS = "com.rappidstudios.tankwar.unlockallmodels";

	private static string SKU_APPLE_UNLOCKALL_MODELS = "com.rappidstudios.tankwar.unlockallmodels";

	private static string SKU_GOOGLE_UNLOCKALL_HATS = "com.rappidstudios.tankwar.unlockallhats";

	private static string SKU_APPLE_UNLOCKALL_HATS = "com.rappidstudios.tankwar.unlockallhats";

	private static string SKU_GOOGLE_UNLOCKALL_OFFER = "com.rappidstudios.tankwar.unlockall.offer";

	private static string SKU_APPLE_UNLOCKALL_OFFER = "com.rappidstudios.tankwar.unlockall.offer";

	private static string SKU_GOOGLE_GEMPACK_1200 = "com.rappidstudios.tankwar.gempack_1200";

	private static string SKU_APPLE_GEMPACK_1200 = "com.rappidstudios.tankwar.gempack_1200";

	private static string SKU_GOOGLE_GEMPACK_3000 = "com.rappidstudios.tankwar.gempack_3000";

	private static string SKU_APPLE_GEMPACK_3000 = "com.rappidstudios.tankwar.gempack_3000";

	private static string SKU_GOOGLE_GEMPACK_8000 = "com.rappidstudios.tankwar.gempack_8000";

	private static string SKU_APPLE_GEMPACK_8000 = "com.rappidstudios.tankwar.gempack_8000";

	private static string SKU_GOOGLE_MAXSTATS = "com.rappidstudios.tankwar.maxstats";

	private static string SKU_APPLE_MAXSTATS = "com.rappidstudios.tankwar.maxstats";

	private bool showDebug = true;

	private void Awake()
	{
		uimanager = GameObject.FindGameObjectWithTag("Ui_Manager").GetComponent<Ui_Manager>();
	}

	private void Start()
	{
		if (m_StoreController == null)
		{
			InitializePurchasing();
		}
	}

	private void InitializePurchasing()
	{
		if (!IsInitialized())
		{
			ConfigurationBuilder configurationBuilder = ConfigurationBuilder.Instance(StandardPurchasingModule.Instance());
			configurationBuilder.AddProduct(productID_noAds, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_NOADS, "GooglePlay" },
				{ SKU_APPLE_NOADS, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_unlockAll, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_UNLOCKALL, "GooglePlay" },
				{ SKU_APPLE_UNLOCKALL, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_unlockAllClassic, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_UNLOCKALL_CLASSIC, "GooglePlay" },
				{ SKU_APPLE_UNLOCKALL_CLASSIC, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_unlockAllModels, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_UNLOCKALL_MODELS, "GooglePlay" },
				{ SKU_APPLE_UNLOCKALL_MODELS, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_unlockAllHats, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_UNLOCKALL_HATS, "GooglePlay" },
				{ SKU_APPLE_UNLOCKALL_HATS, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_unlockAll_offer, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_UNLOCKALL_OFFER, "GooglePlay" },
				{ SKU_APPLE_UNLOCKALL_OFFER, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_gempack_1200, ProductType.Consumable, new IDs
			{
				{ SKU_GOOGLE_GEMPACK_1200, "GooglePlay" },
				{ SKU_APPLE_GEMPACK_1200, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_gempack_3000, ProductType.Consumable, new IDs
			{
				{ SKU_GOOGLE_GEMPACK_3000, "GooglePlay" },
				{ SKU_APPLE_GEMPACK_3000, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_gempack_8000, ProductType.Consumable, new IDs
			{
				{ SKU_GOOGLE_GEMPACK_8000, "GooglePlay" },
				{ SKU_APPLE_GEMPACK_8000, "AppleAppStore" }
			});
			configurationBuilder.AddProduct(productID_maxStats, ProductType.NonConsumable, new IDs
			{
				{ SKU_GOOGLE_MAXSTATS, "GooglePlay" },
				{ SKU_APPLE_MAXSTATS, "AppleAppStore" }
			});
			UnityPurchasing.Initialize(this, configurationBuilder);
		}
	}

	private bool IsInitialized()
	{
		return m_StoreController != null && m_StoreExtensionProvider != null;
	}

	private void BuyProductID(string productId)
	{
		try
		{
			if (IsInitialized())
			{
				Product product = m_StoreController.products.WithID(productId);
				if (product != null && product.availableToPurchase)
				{
					DebugIt(string.Format("Purchasing product asychronously: '{0}'", product.definition.id));
					m_StoreController.InitiatePurchase(product);
				}
				else
				{
					DebugIt("BuyProductID: FAIL. Not purchasing product, either is not found or is not available for purchase");
				}
			}
			else
			{
				DebugIt("BuyProductID FAIL. Not initialized.");
			}
		}
		catch (Exception ex)
		{
			DebugIt("BuyProductID: FAIL. Exception during purchase. " + ex);
		}
	}

	private void RestorePurchasesLogic()
	{
		if (!IsInitialized())
		{
			DebugIt("RestorePurchases FAIL. Not initialized.");
		}
		else if (Application.platform == RuntimePlatform.IPhonePlayer || Application.platform == RuntimePlatform.OSXPlayer)
		{
			DebugIt("RestorePurchases started ...");
			IAppleExtensions extension = m_StoreExtensionProvider.GetExtension<IAppleExtensions>();
			extension.RestoreTransactions((bool result) =>
			{
				DebugIt("RestorePurchases continuing: " + result + ". If no further messages, no purchases available to restore.");
			});
		}
		else
		{
			DebugIt("RestorePurchases FAIL. Not supported on this platform. Current = " + Application.platform);
		}
	}

	public void OnInitialized(IStoreController controller, IExtensionProvider extensions)
	{
		DebugIt("OnInitialized: PASS");
		m_StoreController = controller;
		m_StoreExtensionProvider = extensions;
	}

	public void OnInitializeFailed(InitializationFailureReason error)
	{
		DebugIt("OnInitializeFailed InitializationFailureReason:" + error);
	}

	public PurchaseProcessingResult ProcessPurchase(PurchaseEventArgs args)
	{
		if (string.Equals(args.purchasedProduct.definition.id, productID_noAds, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockNoAds();
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_unlockAll, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockAllPlayers();
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_unlockAllClassic, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockAllPlayers_Classic();
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_unlockAllModels, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockAllPlayers_Models();
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_unlockAllHats, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockAllPlayers_Hats();
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_unlockAll_offer, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockAllPlayers();
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_gempack_1200, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockGems(1200);
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_gempack_3000, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockGems(3000);
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_gempack_8000, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockGems(8000);
		}
		else if (string.Equals(args.purchasedProduct.definition.id, productID_maxStats, StringComparison.Ordinal))
		{
			DebugIt(string.Format("ProcessPurchase: PASS. Product: '{0}'", args.purchasedProduct.definition.id));
			UnlockMaxStats();
		}
		return PurchaseProcessingResult.Complete;
	}

	public void OnPurchaseFailed(Product product, PurchaseFailureReason failureReason)
	{
		DebugIt(string.Format("OnPurchaseFailed: FAIL. Product: '{0}', PurchaseFailureReason: {1}", product.definition.storeSpecificId, failureReason));
	}

	public void RestorePurchases()
	{
		DebugIt("RestorePurchases");
		RestorePurchasesLogic();
	}

	public void PurchaseNoAds()
	{
		DebugIt("PurchaseNoAds");
		BuyProductID(productID_noAds);
	}

	private void UnlockNoAds()
	{
		DebugIt("UnlockNoAds");
		uimanager.UnlockNoAds();
	}

	public void PurchaseAllPlayers()
	{
		DebugIt("PurchaseAllPlayers");
		BuyProductID(productID_unlockAll);
	}

	public void PurchaseAllPlayers_Offer()
	{
		DebugIt("PurchaseAllPlayers_Offer");
		BuyProductID(productID_unlockAll_offer);
	}

	private void UnlockAllPlayers()
	{
		DebugIt("UnlockAllPlayers");
		uimanager.UnlockAllPlayers(true);
	}

	public void PurchaseAllPlayers_Classic()
	{
		DebugIt("PurchaseAllPlayers_Classic");
		BuyProductID(productID_unlockAllClassic);
	}

	private void UnlockAllPlayers_Classic()
	{
		DebugIt("UnlockAllPlayers_Classic");
		uimanager.UnlockAllPlayersClassic(true);
	}

	public void PurchaseAllPlayers_Models()
	{
		DebugIt("PurchaseAllPlayers_Models");
		BuyProductID(productID_unlockAllModels);
	}

	private void UnlockAllPlayers_Models()
	{
		DebugIt("UnlockAllPlayers_Models");
		uimanager.UnlockAllPlayersLegendary(true);
	}

	public void PurchaseAllPlayers_Hats()
	{
		DebugIt("PurchaseAllPlayers_Hats");
		BuyProductID(productID_unlockAllHats);
	}

	private void UnlockAllPlayers_Hats()
	{
		DebugIt("UnlockAllPlayers_Hats");
		uimanager.UnlockAllPlayersHats(true);
	}

	public void PurchaseGemPack_1200()
	{
		DebugIt("PurchaseGemPack_1200");
		BuyProductID(productID_gempack_1200);
	}

	public void PurchaseGemPack_3000()
	{
		DebugIt("PurchaseGemPack_3000");
		BuyProductID(productID_gempack_3000);
	}

	public void PurchaseGemPack_8000()
	{
		DebugIt("PurchaseGemPack_8000");
		BuyProductID(productID_gempack_8000);
	}

	private void UnlockGems(int amount)
	{
		DebugIt("UnlockGems " + amount);
		PlayerPrefs_Saves.SaveConsumables(amount);
		PlayerPrefs.Save();
	}

	public void PurchaseMaxStats()
	{
		DebugIt("PurchaseMaxStats");
		BuyProductID(productID_maxStats);
	}

	public void UnlockMaxStats()
	{
		DebugIt("UnlockMaxStats");
		uimanager.UnlockMaxStats();
	}

	private void DebugIt(string msg)
	{
		if (showDebug)
		{
			Debug.Log("UIAP " + msg);
		}
	}
}
