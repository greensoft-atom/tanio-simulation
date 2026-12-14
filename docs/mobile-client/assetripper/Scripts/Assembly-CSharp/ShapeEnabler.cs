using UnityEngine;

public class ShapeEnabler : MonoBehaviour
{
	public ShapeLogic shapeLogic;

	public ShapeTakeDamage shapeTakeDamage;

	public Collider thisCollider;

	private void Awake()
	{
		shapeLogic.enabled = false;
		thisCollider.enabled = false;
	}

	private void OnBecameInvisible()
	{
		shapeLogic.enabled = false;
		thisCollider.enabled = false;
		if (shapeTakeDamage.healthCanvas.activeInHierarchy)
		{
			shapeTakeDamage.healthCanvas.SetActive(value: false);
		}
	}

	private void OnBecameVisible()
	{
		shapeLogic.enabled = true;
		thisCollider.enabled = true;
		if (!shapeTakeDamage.IsFull())
		{
			shapeTakeDamage.healthCanvas.SetActive(value: true);
		}
	}
}
