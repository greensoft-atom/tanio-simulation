namespace UnityEngine.Rendering;

public struct RenderTargetIdentifier
{
	private BuiltinRenderTextureType m_Type;

	private int m_NameID;

	private int m_InstanceID;

	public RenderTargetIdentifier(BuiltinRenderTextureType type)
	{
		m_Type = type;
		m_NameID = -1;
		m_InstanceID = 0;
	}

	public RenderTargetIdentifier(string name)
	{
		m_Type = BuiltinRenderTextureType.None;
		m_NameID = Shader.PropertyToID(name);
		m_InstanceID = 0;
	}

	public RenderTargetIdentifier(int nameID)
	{
		m_Type = BuiltinRenderTextureType.None;
		m_NameID = nameID;
		m_InstanceID = 0;
	}

	public RenderTargetIdentifier(Texture tex)
	{
		m_Type = ((!(tex == null) && !(tex is RenderTexture)) ? BuiltinRenderTextureType.BindableTexture : BuiltinRenderTextureType.None);
		m_NameID = -1;
		m_InstanceID = (tex ? tex.GetInstanceID() : 0);
	}

	public static implicit operator RenderTargetIdentifier(BuiltinRenderTextureType type)
	{
		return new RenderTargetIdentifier(type);
	}

	public static implicit operator RenderTargetIdentifier(string name)
	{
		return new RenderTargetIdentifier(name);
	}

	public static implicit operator RenderTargetIdentifier(int nameID)
	{
		return new RenderTargetIdentifier(nameID);
	}

	public static implicit operator RenderTargetIdentifier(Texture tex)
	{
		return new RenderTargetIdentifier(tex);
	}

	public override string ToString()
	{
		return UnityString.Format("Type {0} NameID {1} InstanceID {2}", m_Type, m_NameID, m_InstanceID);
	}

	public override int GetHashCode()
	{
		return (m_Type.GetHashCode() * 23 + m_NameID.GetHashCode()) * 23 + m_InstanceID.GetHashCode();
	}

	public override bool Equals(object obj)
	{
		if (!(obj is RenderTargetIdentifier renderTargetIdentifier))
		{
			return false;
		}
		return m_Type == renderTargetIdentifier.m_Type && m_NameID == renderTargetIdentifier.m_NameID && m_InstanceID == renderTargetIdentifier.m_InstanceID;
	}

	public bool Equals(RenderTargetIdentifier rhs)
	{
		return m_Type == rhs.m_Type && m_NameID == rhs.m_NameID && m_InstanceID == rhs.m_InstanceID;
	}

	public static bool operator ==(RenderTargetIdentifier lhs, RenderTargetIdentifier rhs)
	{
		return lhs.m_Type == rhs.m_Type && lhs.m_NameID == rhs.m_NameID && lhs.m_InstanceID == rhs.m_InstanceID;
	}

	public static bool operator !=(RenderTargetIdentifier lhs, RenderTargetIdentifier rhs)
	{
		return lhs.m_Type != rhs.m_Type || lhs.m_NameID != rhs.m_NameID || lhs.m_InstanceID != rhs.m_InstanceID;
	}
}
