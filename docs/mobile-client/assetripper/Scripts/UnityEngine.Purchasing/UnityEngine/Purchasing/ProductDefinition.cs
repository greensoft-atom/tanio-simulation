namespace UnityEngine.Purchasing;

public class ProductDefinition
{
	public string id { get; private set; }

	public string storeSpecificId { get; private set; }

	public ProductType type { get; private set; }

	public bool enabled { get; private set; }

	private ProductDefinition()
	{
	}

	public ProductDefinition(string id, string storeSpecificId, ProductType type)
		: this(id, storeSpecificId, type, enabled: true)
	{
	}

	public ProductDefinition(string id, string storeSpecificId, ProductType type, bool enabled)
	{
		this.id = id;
		this.storeSpecificId = storeSpecificId;
		this.type = type;
		this.enabled = enabled;
	}

	public ProductDefinition(string id, ProductType type)
		: this(id, id, type)
	{
	}

	public override bool Equals(object obj)
	{
		if (obj == null)
		{
			return false;
		}
		if (!(obj is ProductDefinition productDefinition))
		{
			return false;
		}
		return id == productDefinition.id;
	}

	public override int GetHashCode()
	{
		return id.GetHashCode();
	}
}
