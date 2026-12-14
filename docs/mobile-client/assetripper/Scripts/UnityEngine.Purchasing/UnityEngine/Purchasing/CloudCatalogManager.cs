using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.Serialization;
using SimpleJson;

namespace UnityEngine.Purchasing;

internal class CloudCatalogManager
{
	private IAsyncUtil m_AsyncUtil;

	private string m_CacheFileName;

	private ILogger m_Logger;

	private string m_CatalogURL;

	private string m_StoreName;

	private const int kMaxRetryDelayInSeconds = 300;

	internal CloudCatalogManager(IAsyncUtil util, string cacheFile, ILogger logger, string catalogURL, string storeName)
	{
		m_AsyncUtil = util;
		m_CacheFileName = cacheFile;
		m_Logger = logger;
		m_CatalogURL = catalogURL;
		m_StoreName = storeName;
	}

	internal void FetchProducts(Action<HashSet<ProductDefinition>> callback, int delayInSeconds)
	{
		m_Logger.Log("Fetching IAP cloud catalog...");
		m_AsyncUtil.Get(m_CatalogURL, (string response) =>
		{
			m_Logger.Log("Fetched catalog");
			try
			{
				HashSet<ProductDefinition> obj = ParseProductsFromJSON(response, m_StoreName);
				TryPersistCatalog(response);
				callback(obj);
			}
			catch (SerializationException message)
			{
				m_Logger.LogError("Error parsing IAP catalog", message);
				m_Logger.Log(response);
				callback(TryLoadCachedCatalog());
			}
		}, (string error) =>
		{
			HashSet<ProductDefinition> hashSet = TryLoadCachedCatalog();
			if (hashSet.Count > 0)
			{
				m_Logger.Log("Failed to fetch IAP catalog, using cache.");
				callback(hashSet);
			}
			else
			{
				delayInSeconds = Math.Max(5, delayInSeconds * 2);
				delayInSeconds = Math.Min(300, delayInSeconds);
				m_AsyncUtil.Schedule(() =>
				{
					FetchProducts(callback, delayInSeconds);
				}, delayInSeconds);
			}
		});
	}

	internal static HashSet<ProductDefinition> ParseProductsFromJSON(string json, string storeName)
	{
		HashSet<ProductDefinition> hashSet = new HashSet<ProductDefinition>();
		try
		{
			JsonObject jsonObject = (JsonObject)global::SimpleJson.SimpleJson.DeserializeObject(json);
			jsonObject.TryGetValue("products", out var value);
			string key = CamelCaseToSnakeCase(storeName);
			foreach (JsonObject item in (JsonArray)value)
			{
				item.TryGetValue("id", out var value2);
				item.TryGetValue("store_ids", out var value3);
				item.TryGetValue("type", out var value4);
				item.TryGetValue("enabled", out var value5);
				JsonObject jsonObject3 = (JsonObject)value3;
				string storeSpecificId = (string)value2;
				if (jsonObject3 != null && jsonObject3.ContainsKey(key))
				{
					object value6 = null;
					jsonObject3.TryGetValue(key, out value6);
					if (value6 != null)
					{
						storeSpecificId = (string)value6;
					}
				}
				ProductType type = (ProductType)Enum.Parse(typeof(ProductType), (string)value4);
				bool enabled = true;
				if (value5 != null && (value5 is bool || value5 is bool))
				{
					enabled = (bool)value5;
				}
				hashSet.Add(new ProductDefinition((string)value2, storeSpecificId, type, enabled));
			}
			return hashSet;
		}
		catch (Exception innerException)
		{
			throw new SerializationException("Error parsing JSON", innerException);
		}
	}

	internal static string CamelCaseToSnakeCase(string s)
	{
		IEnumerable<string> source = s.Select((char a, int b) => (!char.IsUpper(a) || b <= 0) ? char.ToLower(a).ToString() : ("_" + char.ToLower(a)));
		return source.Aggregate((string a, string b) => a + b);
	}

	private void TryPersistCatalog(string response)
	{
		if (m_CacheFileName == null)
		{
			return;
		}
		try
		{
			File.WriteAllText(m_CacheFileName, response);
		}
		catch (Exception message)
		{
			m_Logger.LogError("Failed persisting IAP catalog", message);
		}
	}

	private HashSet<ProductDefinition> TryLoadCachedCatalog()
	{
		if (m_CacheFileName != null && File.Exists(m_CacheFileName))
		{
			try
			{
				string json = File.ReadAllText(m_CacheFileName);
				return ParseProductsFromJSON(json, m_StoreName);
			}
			catch (Exception message)
			{
				m_Logger.LogError("Error loading cached catalog", message);
			}
		}
		return new HashSet<ProductDefinition>();
	}
}
