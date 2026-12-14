using UnityEngine.Scripting;

namespace UnityEngine;

[UsedByNativeCode]
public struct ContactPoint2D
{
	internal Vector2 m_Point;

	internal Vector2 m_Normal;

	internal Vector2 m_RelativeVelocity;

	internal float m_Separation;

	internal float m_NormalImpulse;

	internal float m_TangentImpulse;

	internal int m_Collider;

	internal int m_OtherCollider;

	internal int m_Rigidbody;

	internal int m_OtherRigidbody;

	internal int m_Enabled;

	public Vector2 point => m_Point;

	public Vector2 normal => m_Normal;

	public float separation => m_Separation;

	public float normalImpulse => m_NormalImpulse;

	public float tangentImpulse => m_TangentImpulse;

	public Vector2 relativeVelocity => m_RelativeVelocity;

	public Collider2D collider => Physics2D.GetColliderFromInstanceID(m_Collider);

	public Collider2D otherCollider => Physics2D.GetColliderFromInstanceID(m_OtherCollider);

	public Rigidbody2D rigidbody => Physics2D.GetRigidbodyFromInstanceID(m_Rigidbody);

	public Rigidbody2D otherRigidbody => Physics2D.GetRigidbodyFromInstanceID(m_OtherRigidbody);

	public bool enabled => m_Enabled == 1;
}
