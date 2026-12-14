using System.Collections.Generic;
using UnityEngine.Purchasing.Extension;

namespace UnityEngine.Purchasing;

public class ConfigurationBuilder
{
	private PurchasingFactory m_Factory;

	private HashSet<ProductDefinition> m_Products = new HashSet<ProductDefinition>();

	public bool useCloudCatalog { get; set; }

	public HashSet<ProductDefinition> products => m_Products;

	internal PurchasingFactory factory => m_Factory;

	internal ConfigurationBuilder(PurchasingFactory factory)
	{
		m_Factory = factory;
	}

	public T Configure<T>() where T : IStoreConfiguration
	{
		return m_Factory.GetConfig<T>();
	}

	public static ConfigurationBuilder Instance(IPurchasingModule first, params IPurchasingModule[] rest)
	{
		PurchasingFactory purchasingFactory = new PurchasingFactory(first, rest);
		return new ConfigurationBuilder(purchasingFactory);
	}

	public ConfigurationBuilder AddProduct(string id, ProductType type)
	{
		return AddProduct(id, type, null);
	}

	public ConfigurationBuilder AddProduct(string id, ProductType type, IDs storeIDs)
	{
		string storeSpecificId = id;
		if (storeIDs != null)
		{
			storeSpecificId = storeIDs.SpecificIDForStore(factory.storeName, id);
		}
		ProductDefinition item = new ProductDefinition(id, storeSpecificId, type);
		m_Products.Add(item);
		return this;
	}

	public ConfigurationBuilder AddProducts(IEnumerable<ProductDefinition> products)
	{
		foreach (ProductDefinition product in products)
		{
			m_Products.Add(product);
		}
		return this;
	}
}
