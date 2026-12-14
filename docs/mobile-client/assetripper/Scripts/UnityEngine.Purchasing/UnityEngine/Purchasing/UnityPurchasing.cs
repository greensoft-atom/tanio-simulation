using System;
using System.Collections.Generic;
using System.IO;

namespace UnityEngine.Purchasing;

public abstract class UnityPurchasing
{
	private const string kCatalogURL = "https://catalog.iap.cloud.unity3d.com";

	public static void Initialize(IStoreListener listener, ConfigurationBuilder builder)
	{
		Initialize(listener, builder, Debug.unityLogger, Application.persistentDataPath, new UnityAnalytics(), InstantiateCatalog(builder.factory.storeName));
	}

	public static void ClearTransactionLog()
	{
		TransactionLog transactionLog = new TransactionLog(Debug.unityLogger, Application.persistentDataPath);
		transactionLog.Clear();
	}

	internal static void Initialize(IStoreListener listener, ConfigurationBuilder builder, ILogger logger, string persistentDatapath, IUnityAnalytics analytics, CloudCatalogManager catalog)
	{
		TransactionLog tDb = new TransactionLog(logger, persistentDatapath);
		PurchasingManager manager = new PurchasingManager(tDb, logger, builder.factory.service, builder.factory.storeName);
		AnalyticsReporter analytics2 = new AnalyticsReporter(analytics);
		StoreListenerProxy proxy = new StoreListenerProxy(listener, analytics2, builder.factory);
		FetchAndMergeProducts(builder.useCloudCatalog, builder.products, catalog, (HashSet<ProductDefinition> response) =>
		{
			manager.Initialize(proxy, response);
		});
	}

	internal static void FetchAndMergeProducts(bool useCatalog, HashSet<ProductDefinition> localProductSet, CloudCatalogManager catalog, Action<HashSet<ProductDefinition>> callback)
	{
		if (useCatalog)
		{
			catalog.FetchProducts((HashSet<ProductDefinition> cloudProducts) =>
			{
				HashSet<ProductDefinition> hashSet = new HashSet<ProductDefinition>(localProductSet);
				foreach (ProductDefinition cloudProduct in cloudProducts)
				{
					hashSet.Remove(cloudProduct);
					hashSet.Add(cloudProduct);
				}
				callback(hashSet);
			}, 0);
		}
		else
		{
			callback(localProductSet);
		}
	}

	private static CloudCatalogManager InstantiateCatalog(string storeName)
	{
		GameObject gameObject = new GameObject();
		Object.DontDestroyOnLoad(gameObject);
		gameObject.name = "Unity IAP";
		gameObject.hideFlags = HideFlags.HideInHierarchy | HideFlags.HideInInspector;
		AsyncUtil util = gameObject.AddComponent<AsyncUtil>();
		string text = Path.Combine(Path.Combine(Application.persistentDataPath, "Unity"), Path.Combine(Application.cloudProjectId, "IAP"));
		string cacheFile = null;
		try
		{
			Directory.CreateDirectory(text);
			cacheFile = Path.Combine(text, "catalog.json");
		}
		catch (Exception message)
		{
			Debug.unityLogger.LogError("Unable to cache IAP catalog", message);
		}
		string catalogURL = string.Format("{0}/{1}", "https://catalog.iap.cloud.unity3d.com", Application.cloudProjectId);
		return new CloudCatalogManager(util, cacheFile, Debug.unityLogger, catalogURL, storeName);
	}
}
